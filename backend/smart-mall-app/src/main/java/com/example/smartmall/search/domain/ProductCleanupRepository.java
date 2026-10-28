package com.example.smartmall.search.domain;
import java.time.LocalDateTime;
import java.util.*;
public interface ProductCleanupRepository {
    boolean lockNamespace(String namespace);
    Optional<ProductCleanupTask> findRequest(long actor,UUID requestId);
    Optional<ProductCleanupTask> find(long id,String namespace);
    Optional<ProductCleanupTask> incarnation(String namespace,int generation,String uuid);
    List<ProductCleanupTask> list(String namespace,Long cursor,int limit);
    Optional<String> reconciliationHash(long taskId);
    void audit(long actor,String trace,long taskId,String action,String safeJson);
    void insert(ProductCleanupTask task,UUID requestId,LocalDateTime now);
    Optional<ProductCleanupTask> lock(long id,String namespace);
    Optional<ProductCleanupClaim> claim(String namespace,String owner,String token,LocalDateTime now,LocalDateTime until);
    Optional<ProductCleanupTask> owned(ProductCleanupClaim claim,LocalDateTime now);
    boolean heartbeat(ProductCleanupClaim claim,LocalDateTime now,LocalDateTime until);
    void attempt(long id,LocalDateTime now);
    void complete(long id,ProductIndexRemoval.Result outcome,LocalDateTime now);
    void review(long id,String error,LocalDateTime now);
    void defer(long id,String error,LocalDateTime next,LocalDateTime now);
    void cancel(long id,LocalDateTime now);
    void resume(long id,long actor,String previewHash,LocalDateTime now);
}
