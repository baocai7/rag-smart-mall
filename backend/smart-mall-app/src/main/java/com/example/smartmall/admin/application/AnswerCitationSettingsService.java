package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.AnswerCitationSettingsRepository;
import com.example.smartmall.admin.domain.AnswerCitationSettingsRepository.Version;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.model.AnswerCitationLimit;
import com.example.smartmall.shared.model.AnswerCitationLimitProvider;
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
public class AnswerCitationSettingsService implements AnswerCitationLimitProvider {
    private static final ObjectReader JSON = new ObjectMapper().readerFor(JsonNode.class)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final AnswerCitationSettingsRepository repository;
    private final AnswerCitationLimit defaults;
    private final CurrentPrincipalProvider principals;
    private final TraceIdGenerator traceIds;

    public AnswerCitationSettingsService(AnswerCitationSettingsRepository repository, AnswerCitationLimit defaults,
            CurrentPrincipalProvider principals, TraceIdGenerator traceIds) {
        this.repository=repository; this.defaults=defaults; this.principals=principals; this.traceIds=traceIds;
    }

    @Override
    @Transactional(readOnly=true, propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, timeout=5)
    public AnswerCitationLimit current() {
        try { return effective(repository.active()).limits(); }
        catch (DataAccessException ex) { throw unavailable(); }
    }

    @Transactional(readOnly=true, isolation=Isolation.READ_COMMITTED, timeout=5)
    public Snapshot read() {
        long actor=authorize();
        try {
            var observed=repository.active();
            var active=effective(observed);
            var history=repository.history().stream().map(this::entry).toList();
            var snapshot=new Snapshot(active,defaults,history);
            var latest=repository.active();
            recheck(actor);
            if(!observed.equals(latest))throw conflict();
            return snapshot;
        } catch (DataAccessException ex) { throw unavailable(); }
    }

    @Transactional(isolation=Isolation.READ_COMMITTED, timeout=5)
    public Effective publish(int expectedVersion, AnswerCitationLimit limits) {
        if(expectedVersion<0 || expectedVersion==Integer.MAX_VALUE || limits==null) throw invalid();
        long actor=authorize();
        try {
            var previous=effective(repository.active());
            if(previous.version()!=expectedVersion) throw conflict();
            if(expectedVersion>0 && !repository.retire(expectedVersion)) throw conflict();
            int version=repository.nextVersion();
            if(version<1) throw unavailable();
            var inserted=repository.insert(version,json(limits),actor);
            var result=effective(Optional.of(inserted));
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
    private Effective effective(Optional<Version> version) {
        if(version.isEmpty()) return new Effective(0,"DEPLOYMENT_DEFAULT",defaults,null);
        var v=version.get();
        if(v.version()<1 || !"ACTIVE".equals(v.status()) || v.effectiveAt()==null) throw unavailable();
        return new Effective(v.version(),"DATABASE_ACTIVE",parse(v),v.effectiveAt());
    }
    // Pure decoder used by the combined policy reader inside its single transaction; no nested current() call.
    AnswerCitationLimit decodeCurrent(Optional<Version> version) { return effective(version).limits(); }
    private Entry entry(Version v) {
        if(v.version()<1 || !Set.of("ACTIVE","RETIRED").contains(v.status()) || v.effectiveAt()==null) throw unavailable();
        return new Entry(v.version(),v.status(),parse(v),v.effectiveAt());
    }
    private AnswerCitationLimit parse(Version v) {
        if(v.sensitive() || v.valueJson()==null || v.valueJson().length()>1024) throw unavailable();
        try {
            JsonNode n=JSON.readTree(v.valueJson());
            if(n==null || !n.isObject() || n.size()!=1 || !integer(n.get("maxCitations"))) throw unavailable();
            return new AnswerCitationLimit(n.get("maxCitations").intValue());
        } catch (java.io.IOException | IllegalArgumentException ex) { throw unavailable(); }
    }
    private boolean integer(JsonNode n) { return n!=null && n.isIntegralNumber() && n.canConvertToInt(); }
    private String json(AnswerCitationLimit limits) {
        return "{\"maxCitations\":"+limits.maxCitations()+"}";
    }
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Expected version and answer citation limit are invalid.");}
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Answer citation settings changed; refresh and retry.");}
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Answer citation settings are temporarily unavailable.");}
    public record Effective(int version,String source,AnswerCitationLimit limits,Instant effectiveAt) { }
    public record Entry(int version,String status,AnswerCitationLimit limits,Instant effectiveAt) { }
    public record Snapshot(Effective effective,AnswerCitationLimit deploymentDefaults,List<Entry> history) {
        public Snapshot { history=List.copyOf(history); }
    }
}
