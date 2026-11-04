package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.KnowledgeRetrievalSettingsRepository;
import com.example.smartmall.admin.domain.KnowledgeRetrievalSettingsRepository.Version;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import java.time.Instant;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class KnowledgeRetrievalSettingsService {
    private static final ObjectReader JSON = new ObjectMapper().readerFor(JsonNode.class)
            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final KnowledgeRetrievalSettingsRepository repository;
    private final KnowledgeRetrievalSettings defaults;
    private final CurrentPrincipalProvider principals;
    private final TraceIdGenerator traceIds;

    public KnowledgeRetrievalSettingsService(KnowledgeRetrievalSettingsRepository repository, KnowledgeRetrievalSettings defaults,
            CurrentPrincipalProvider principals, TraceIdGenerator traceIds) {
        this.repository=repository; this.defaults=defaults; this.principals=principals; this.traceIds=traceIds;
    }

    @Transactional(readOnly=true, propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, timeout=5)
    public KnowledgeRetrievalSettings current() {
        try { return decodeCurrent(observe()); }
        catch (DataAccessException ex) { throw unavailable(); }
    }

    @Transactional(readOnly=true, isolation=Isolation.READ_COMMITTED, timeout=5)
    public Snapshot read() {
        long actor=authorize();
        try {
            var observed=observe();
            var active=effective(observed);
            var history=repository.history().stream().map(this::entry).toList();
            var snapshot=new Snapshot(active,defaults,history);
            var latest=observe();
            recheck(actor);
            if(!observed.equals(latest))throw conflict();
            return snapshot;
        } catch (DataAccessException ex) { throw unavailable(); }
    }

    @Transactional(isolation=Isolation.READ_COMMITTED, timeout=5)
    public Effective publish(int expectedVersion, KnowledgeRetrievalSettings limits) {
        if(expectedVersion<0 || expectedVersion==Integer.MAX_VALUE || limits==null) throw invalid();
        long actor=authorize();
        try {
            var previous=effective(observe());
            if(previous.version()!=expectedVersion) throw conflict();
            if(expectedVersion>0 && !repository.retire(expectedVersion)) throw conflict();
            int version=repository.nextVersion();
            if(version<1) throw unavailable();
            var inserted=repository.insert(version,json(limits),actor);
            var result=effective(new Observed(Optional.of(inserted),List.of()));
            repository.audit(actor,TraceContext.currentTraceId().orElseGet(traceIds::next),inserted.id(),
                    json(previous.limits()),json(result.limits()));
            recheck(actor);
            return result;
        } catch (DuplicateKeyException ex) { throw conflict(); }
        catch (DataAccessException ex) { throw unavailable(); }
    }

    private long authorize() {
        long actor=principals.current().filter(p->p.userId()>0)
                .orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        try {
            if(!repository.mayManage(actor)) throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform configuration permission is required.");
            return actor;
        } catch (DataAccessException ex) { throw unavailable(); }
    }
    private void recheck(long actor) {
        if(authorize()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform configuration permission is required.");
    }
    record Observed(Optional<Version> active, List<KnowledgeRetrievalSettingsRepository.LegacyValue> legacy) {
        Observed { legacy=List.copyOf(legacy); }
    }
    Observed observe() {
        var active=repository.active();
        return new Observed(active,active.isPresent()?List.of():repository.legacy());
    }
    KnowledgeRetrievalSettings decodeCurrent(Observed observed) { return effective(observed).limits(); }
    private Effective effective(Observed observed) {
        if(observed.active().isEmpty()) {
            if(observed.legacy().isEmpty())return new Effective(0,"DEPLOYMENT_DEFAULT",defaults,null);
            var values=new HashMap<String,JsonNode>();
            for(var row:observed.legacy()) {
                if(row.version()<1 || !"ACTIVE".equals(row.status()) || row.effectiveAt()==null || row.sensitive())throw unavailable();
                JsonNode n=read(row.valueJson());
                if(n.size()!=1 || !n.has("value") || values.put(row.key(),n.get("value"))!=null)throw unavailable();
            }
            if(!values.keySet().equals(Set.of("rag.similarity_threshold","rag.bm25_top_k","rag.knn_top_k")))throw unavailable();
            return new Effective(0,"LEGACY_ACTIVE_KEY_SET",typed(values.get("rag.similarity_threshold"),values.get("rag.bm25_top_k"),values.get("rag.knn_top_k")),null);
        }
        var v=observed.active().get();
        if(v.version()<1 || !"ACTIVE".equals(v.status()) || v.effectiveAt()==null)throw unavailable();
        return new Effective(v.version(),"DATABASE_ACTIVE",parse(v),v.effectiveAt());
    }
    private Entry entry(Version v) {
        if(v.version()<1 || !Set.of("ACTIVE","RETIRED").contains(v.status()) || v.effectiveAt()==null) throw unavailable();
        return new Entry(v.version(),v.status(),parse(v),v.effectiveAt());
    }
    private KnowledgeRetrievalSettings parse(Version v) {
        if(v.sensitive())throw unavailable();
        JsonNode n=read(v.valueJson());
        if(n.size()!=3)throw unavailable();
        return typed(n.get("similarityThreshold"),n.get("bm25TopK"),n.get("knnTopK"));
    }
    private JsonNode read(String json) {
        if(json==null || json.length()>1024)throw unavailable();
        try { JsonNode n=JSON.readTree(json);if(n==null || !n.isObject())throw unavailable();return n; }
        catch(java.io.IOException | IllegalArgumentException ex){throw unavailable();}
    }
    private KnowledgeRetrievalSettings typed(JsonNode threshold,JsonNode bm25,JsonNode knn) {
        if(threshold==null || !threshold.isNumber() || !integer(bm25) || !integer(knn))throw unavailable();
        try{return new KnowledgeRetrievalSettings(threshold.decimalValue(),bm25.intValue(),knn.intValue());}
        catch(IllegalArgumentException ex){throw unavailable();}
    }
    private boolean integer(JsonNode n){return n!=null && n.isIntegralNumber() && n.canConvertToInt();}
    private String json(KnowledgeRetrievalSettings limits) {
        return "{\"similarityThreshold\":"+limits.similarityThreshold().toPlainString()+",\"bm25TopK\":"+limits.bm25TopK()+",\"knnTopK\":"+limits.knnTopK()+"}";
    }
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Expected version and knowledge retrieval policy are invalid.");}
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge retrieval settings changed; refresh and retry.");}
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge retrieval settings are temporarily unavailable.");}
    public record Effective(int version,String source,KnowledgeRetrievalSettings limits,Instant effectiveAt) { }
    public record Entry(int version,String status,KnowledgeRetrievalSettings limits,Instant effectiveAt) { }
    public record Snapshot(Effective effective,KnowledgeRetrievalSettings deploymentDefaults,List<Entry> history) {
        public Snapshot { history=List.copyOf(history); }
    }
}
