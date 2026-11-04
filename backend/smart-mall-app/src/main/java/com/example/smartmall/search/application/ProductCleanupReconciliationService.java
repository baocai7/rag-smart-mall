package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.*;
import com.example.smartmall.shared.error.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/** ES metadata observation and an audit-backed SQL conclusion. This service has no removal port. */
@Service
@Transactional(propagation=Propagation.NEVER)
public class ProductCleanupReconciliationService {
    private final ProductCleanupTaskService tasks;
    private final ProductIndexInventory inventory;
    private final Clock clock;
    public ProductCleanupReconciliationService(ProductCleanupTaskService tasks,ProductIndexInventory inventory,Clock clock){this.tasks=tasks;this.inventory=inventory;this.clock=clock;}
    public ReconciliationPreview preview(long id){
        if(id<=0)throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup task request.");
        return safe(()->{
            long actor=tasks.authenticatedActor();
            var t=tasks.detail(id);
            var o=inventory.inspect(t.index());
            var page=preview(t,o);
            if(tasks.authenticatedActor()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");
            return page;
        });
    }
    public ProductCleanupAdmissionService.TaskView confirm(long id,ProductCleanupAbsenceConfirmation c){if(c==null)throw invalid();return safe(()->{
        var t=tasks.detail(id);if(!t.index().physicalIndexName().equals(c.physicalIndex())||!t.indexUuid().equals(c.indexUuid()))throw conflict();String hash=confirmationHash(t,c);
        var replay=tasks.reconciliationReplay(id,hash);if(replay.isPresent())return ProductCleanupAdmissionService.view(replay.get());
        var o=inventory.inspect(t.index());var preview=preview(t,o);
        if(!preview.canReconcile()||!Objects.equals(o.indexUuid(),c.observedIndexUuid())||!preview.observationFingerprint().equals(c.observationFingerprint()))throw conflict();
        if(!inventory.inspect(t.index()).equals(o))throw conflict();
        return ProductCleanupAdmissionService.view(tasks.reconcile(t,o,hash));
    });}
    private ReconciliationPreview preview(ProductCleanupTask t,ProductIndexInventory.Observation o){String mode=!o.present()?"INDEX_ABSENT":t.indexUuid().equals(o.indexUuid())?"ORIGINAL_PRESENT":"UUID_REPLACED";
        return new ReconciliationPreview(Long.toString(t.id()),t.index().physicalIndexName(),t.indexUuid(),t.status(),o.present(),o.indexUuid(),o.hasAliases(),mode,Set.of("REVIEW_REQUIRED","CANCELLED").contains(t.status())&&!mode.equals("ORIGINAL_PRESENT"),observationHash(t,o),LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC));}
    private String observationHash(ProductCleanupTask t,ProductIndexInventory.Observation o){return digest("CLEANUP_OBSERVATION_V1|"+t.namespace()+"|"+t.id()+"|"+t.status()+"|"+t.authorizedBy()+"|"+t.generation()+"|"+t.indexUuid()+"|"+t.deleteAttempts()+"|"+t.retryAttempts()+"|"+t.outcome()+"|"+o);}
    private String confirmationHash(ProductCleanupTask t,ProductCleanupAbsenceConfirmation c){return digest("CLEANUP_RECONCILIATION_V1|"+t.namespace()+"|"+t.id()+"|"+c.physicalIndex()+"|"+c.indexUuid()+"|"+c.observedIndexUuid()+"|"+c.observationFingerprint());}
    private String digest(String s){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable.");}}
    private <T>T safe(Supplier<T> operation){try{return operation.get();}catch(ApiException e){throw e;}catch(DataAccessException|IllegalArgumentException|IllegalStateException e){throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Cleanup observation could not be confirmed.");}}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup absence confirmation.");}
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Original UUID, observation or cleanup task changed; refresh and confirm again.");}
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupReconciliationPreview")
    public record ReconciliationPreview(String taskId,String physicalIndex,String indexUuid,String taskStatus,boolean indexPresent,String observedIndexUuid,boolean currentIndexHasAliases,String observation,boolean canReconcile,String observationFingerprint,LocalDateTime observedAt) { }
}
