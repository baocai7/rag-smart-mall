package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.shared.error.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.dao.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(propagation=Propagation.NEVER)
public class ProductCleanupAdmissionService {
    private final ProductCleanupTaskService tasks;
    private final ProductIndexCleanupService previews;
    private final ProductCleanupProperties properties;
    private final ProductSearchIndexProvisioner indexes;
    public ProductCleanupAdmissionService(ProductCleanupTaskService tasks,ProductIndexCleanupService previews,ProductCleanupProperties properties,ProductSearchIndexProvisioner indexes){this.tasks=tasks;this.previews=previews;this.properties=properties;this.indexes=indexes;}
    public TaskView request(ProductCleanupCommand command){if(command==null)throw invalid();return safe(()->{
        String hash=hash(command);var replay=tasks.replay(command,hash);if(replay.isPresent())return view(replay.get());enabled();var review=previews.reviewTarget(command.sourceJobId());
        match(review,command.physicalIndex(),command.indexUuid(),command.candidateFingerprint());return view(tasks.create(command,hash,review));});}
    public TaskView detail(long id){return safe(()->view(tasks.detail(id)));}
    public TaskPage list(Long cursor,int limit){return safe(()->{var rows=tasks.list(cursor,limit);var items=rows.stream().limit(limit).map(ProductCleanupAdmissionService::view).toList();return new TaskPage(items,rows.size()>limit?items.getLast().id():null);});}
    public TaskView cancel(long id){return safe(()->view(tasks.cancel(id)));}
    public TaskView resume(long id,ProductCleanupResumeCommand command){if(command==null)throw invalid();return safe(()->{var t=tasks.detail(id);enabled();if(!Set.of("REVIEW_REQUIRED","CANCELLED").contains(t.status()))throw conflict();var review=previews.reviewTarget(t.sourceJobId());match(review,command.physicalIndex(),command.indexUuid(),command.candidateFingerprint());return view(tasks.resume(id,review));});}
    private void match(ProductIndexCleanupService.Review r,String physical,String uuid,String fingerprint){var c=r.candidate();if(!c.eligible()||!Objects.equals(c.physicalIndex(),physical)||!Objects.equals(c.indexUuid(),uuid)||!Objects.equals(c.candidateFingerprint(),fingerprint))throw conflict();}
    private String hash(ProductCleanupCommand c){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(("CLEANUP_V1|"+indexes.configuredContract().indexPrefix()+"|"+c.sourceJobId()+"|"+c.physicalIndex()+"|"+c.indexUuid()+"|"+c.candidateFingerprint()).getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable.");}}
    private void enabled(){if(!properties.enabled())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index cleanup execution is not enabled.");}
    private <T>T safe(Supplier<T> operation){try{return operation.get();}catch(ApiException e){throw e;}catch(DuplicateKeyException e){throw conflict();}catch(DataAccessException|IllegalStateException|IllegalArgumentException e){throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index cleanup admission is temporarily unavailable.");}}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup confirmation.");}
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Cleanup candidate or task changed; refresh and confirm again.");}
    public static TaskView view(ProductCleanupTask t){String error=t.errorCode();if(error!=null)try{ProductCleanupFailure.valueOf(error);}catch(IllegalArgumentException e){error="CLEANUP_REVIEW_REQUIRED";}
        return new TaskView(Long.toString(t.id()),t.taskNo(),Long.toString(t.sourceJobId()),t.index().physicalIndexName(),t.indexUuid(),t.generation(),t.status(),t.deleteAttempts(),t.retryAttempts(),t.outcome(),error,Long.toString(t.requestedBy()),Long.toString(t.authorizedBy()),t.createdAt(),t.startedAt(),t.finishedAt());}
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupTask")
    public record TaskView(String id,String taskNo,String sourceJobId,String physicalIndex,String indexUuid,int generation,String status,int reservedDeleteAttempts,int retryWindowAttempts,String outcome,String errorCode,String requestedBy,String authorizedBy,LocalDateTime createdAt,LocalDateTime startedAt,LocalDateTime finishedAt) { }
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupTaskPage")
    public record TaskPage(List<TaskView> items,String nextCursor) { }
}
