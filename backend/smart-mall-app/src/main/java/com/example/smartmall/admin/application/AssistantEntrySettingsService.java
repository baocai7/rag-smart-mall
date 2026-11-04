package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.AssistantEntrySettingsRepository;
import com.example.smartmall.admin.domain.AssistantEntrySettingsRepository.Version;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.*;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.*;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import java.time.Instant;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class AssistantEntrySettingsService implements AssistantEntryGate {
    // Preserve existing public/user entry behavior; this is not inferred from frontend Mock values.
    private static final AssistantEntryFlags DEFAULTS=new AssistantEntryFlags(true,true,true);
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final AssistantEntrySettingsRepository repository;
    private final CurrentPrincipalProvider principals;
    private final TraceIdGenerator traces;
    public AssistantEntrySettingsService(AssistantEntrySettingsRepository repository,CurrentPrincipalProvider principals,TraceIdGenerator traces){this.repository=repository;this.principals=principals;this.traces=traces;}
    @Override
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public void check(boolean guide) {
        var flags=load();boolean guest=principals.current().filter(p->p.userId()>0).isEmpty();
        if((guide&&!flags.aiGuide()) || (!guide&&!flags.aiChat()) || (guest&&!flags.guestAiChat()))
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"This assistant entry is temporarily disabled.");
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public AssistantEntryFlags capabilities(){return load();}
    private AssistantEntryFlags load(){try{return effective(repository.active()).flags();}catch(DataAccessException e){throw unavailable();}}
    @Transactional(readOnly=true,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Snapshot read(){
        long actor=authorize();
        try{
            var observed=repository.active();
            var snapshot=new Snapshot(effective(observed),DEFAULTS,repository.history().stream().map(this::entry).toList());
            var latest=repository.active();
            recheck(actor);
            if(!observed.equals(latest))throw conflict();
            return snapshot;
        }catch(DataAccessException e){throw unavailable();}
    }
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    public Effective publish(int expectedVersion,AssistantEntryFlags flags) {
        if(expectedVersion<0 || expectedVersion==Integer.MAX_VALUE || flags==null)throw invalid();
        long actor=authorize();
        try {
            var previous=effective(repository.active());
            if(previous.version()!=expectedVersion || (expectedVersion>0&&!repository.retire(expectedVersion)))throw conflict();
            int next=repository.nextVersion();if(next<1)throw unavailable();
            var inserted=repository.insert(next,json(flags),actor);var result=effective(Optional.of(inserted));
            repository.audit(actor,TraceContext.currentTraceId().orElseGet(traces::next),inserted.id(),json(previous.flags()),json(result.flags()));
            recheck(actor);
            return result;
        }catch(DuplicateKeyException e){throw conflict();}catch(DataAccessException e){throw unavailable();}
    }
    private long authorize(){long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();try{if(!repository.mayManage(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform configuration permission is required.");return actor;}catch(DataAccessException e){throw unavailable();}}
    private void recheck(long actor){if(authorize()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform configuration permission is required.");}
    private Effective effective(Optional<Version> row){if(row.isEmpty())return new Effective(0,"COMPATIBILITY_DEFAULT",DEFAULTS,null);var v=row.get();if(v.version()<1||!"ACTIVE".equals(v.status())||v.effectiveAt()==null)throw unavailable();return new Effective(v.version(),"DATABASE_ACTIVE",parse(v),v.effectiveAt());}
    private Entry entry(Version v){if(v.version()<1||!Set.of("ACTIVE","RETIRED").contains(v.status())||v.effectiveAt()==null)throw unavailable();return new Entry(v.version(),v.status(),parse(v),v.effectiveAt());}
    private AssistantEntryFlags parse(Version v){if(v.sensitive()||v.valueJson()==null||v.valueJson().length()>256)throw unavailable();try{JsonNode n=JSON.readTree(v.valueJson());if(n==null||!n.isObject()||n.size()!=3||!bool(n.get("aiChat"))||!bool(n.get("aiGuide"))||!bool(n.get("guestAiChat")))throw unavailable();return new AssistantEntryFlags(n.get("aiChat").booleanValue(),n.get("aiGuide").booleanValue(),n.get("guestAiChat").booleanValue());}catch(java.io.IOException e){throw unavailable();}}
    private boolean bool(JsonNode n){return n!=null&&n.isBoolean();}
    private String json(AssistantEntryFlags f){return "{\"aiChat\":"+f.aiChat()+",\"aiGuide\":"+f.aiGuide()+",\"guestAiChat\":"+f.guestAiChat()+"}";}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Expected version and assistant entry flags are invalid.");}
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Assistant entry settings changed; refresh and retry.");}
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Assistant entry settings are temporarily unavailable.");}
    public record Effective(int version,String source,AssistantEntryFlags flags,Instant effectiveAt) { }
    public record Entry(int version,String status,AssistantEntryFlags flags,Instant effectiveAt) { }
    public record Snapshot(Effective effective,AssistantEntryFlags compatibilityDefaults,List<Entry> history){public Snapshot{history=List.copyOf(history);}}
}
