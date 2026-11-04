package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.EmbeddingTimeoutSettingsRepository;
import com.example.smartmall.admin.domain.EmbeddingTimeoutSettingsRepository.Version;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.*;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class EmbeddingTimeoutSettingsService implements EmbeddingRequestTimeoutProvider {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final EmbeddingTimeoutSettingsRepository repository;
    private final EmbeddingRequestTimeoutDefaults defaults;
    private final CurrentPrincipalProvider principals;
    private final TraceIdGenerator traces;
    public EmbeddingTimeoutSettingsService(EmbeddingTimeoutSettingsRepository repository,EmbeddingRequestTimeoutDefaults defaults,
            CurrentPrincipalProvider principals,TraceIdGenerator traces) {
        this.repository=repository;this.defaults=defaults;this.principals=principals;this.traces=traces;
    }
    @Override
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Duration current() {
        try {return effective(repository.active()).requestTimeout();}
        catch(DataAccessException e){throw unavailable();}
    }
    @Transactional(readOnly=true,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Snapshot read() {
        long actor=authorize();
        try {
            var observed=repository.active();
            var snapshot=new Snapshot(effective(observed),defaults.requestTimeout(),
                    repository.history().stream().map(this::entry).toList());
            var latest=repository.active();
            recheck(actor);
            if(!observed.equals(latest))throw conflict();
            return snapshot;
        } catch(DataAccessException e){throw unavailable();}
    }
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    public Effective publish(int expectedVersion,int seconds) {
        if(expectedVersion<0 || expectedVersion==Integer.MAX_VALUE || seconds<3 || seconds>60) throw invalid();
        long actor=authorize();
        try {
            var previous=effective(repository.active());
            if(previous.version()!=expectedVersion || (expectedVersion>0 && !repository.retire(expectedVersion))) throw conflict();
            int next=repository.nextVersion();if(next<1)throw unavailable();
            var inserted=repository.insert(next,"{\"requestTimeoutSeconds\":"+seconds+"}",actor);
            var result=effective(Optional.of(inserted));
            repository.audit(actor,TraceContext.currentTraceId().orElseGet(traces::next),inserted.id(),
                    auditJson(previous.requestTimeout()),auditJson(result.requestTimeout()));
            recheck(actor);
            return result;
        } catch(DuplicateKeyException e){throw conflict();}
        catch(DataAccessException e){throw unavailable();}
    }
    private long authorize() {
        long actor=principals.current().filter(p->p.userId()>0)
                .orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        try {
            if(!repository.mayManage(actor)) throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform configuration permission is required.");
            return actor;
        } catch(DataAccessException e){throw unavailable();}
    }
    private void recheck(long actor) {
        if(authorize()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform configuration permission is required.");
    }
    private Effective effective(Optional<Version> row) {
        if(row.isEmpty())return new Effective(0,"DEPLOYMENT_DEFAULT",defaults.requestTimeout(),null);
        var v=row.get();
        if(v.version()<1 || !"ACTIVE".equals(v.status()) || v.effectiveAt()==null) throw unavailable();
        return new Effective(v.version(),"DATABASE_ACTIVE",parse(v),v.effectiveAt());
    }
    private Entry entry(Version v) {
        if(v.version()<1 || !Set.of("ACTIVE","RETIRED").contains(v.status()) || v.effectiveAt()==null)throw unavailable();
        return new Entry(v.version(),v.status(),parse(v),v.effectiveAt());
    }
    private Duration parse(Version v) {
        if(v.sensitive() || v.valueJson()==null || v.valueJson().length()>256)throw unavailable();
        try {
            JsonNode n=JSON.readTree(v.valueJson());
            if(n==null || !n.isObject() || n.size()!=1 || !n.has("requestTimeoutSeconds"))throw unavailable();
            JsonNode seconds=n.get("requestTimeoutSeconds");
            if(!seconds.isIntegralNumber() || !seconds.canConvertToInt() || seconds.intValue()<3 || seconds.intValue()>60)throw unavailable();
            return Duration.ofSeconds(seconds.intValue());
        } catch(java.io.IOException e){throw unavailable();}
    }
    private String auditJson(Duration value){return "{\"requestTimeout\":\""+value+"\"}";}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Expected version and timeout seconds are invalid.");}
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Embedding timeout settings changed; refresh and retry.");}
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Embedding timeout settings are temporarily unavailable.");}
    public record Effective(int version,String source,@JsonFormat(shape=JsonFormat.Shape.STRING) Duration requestTimeout,Instant effectiveAt) { }
    public record Entry(int version,String status,@JsonFormat(shape=JsonFormat.Shape.STRING) Duration requestTimeout,Instant effectiveAt) { }
    public record Snapshot(Effective effective,@JsonFormat(shape=JsonFormat.Shape.STRING) Duration deploymentDefaultTimeout,List<Entry> history) {
        public Snapshot{history=List.copyOf(history);}
    }
}
