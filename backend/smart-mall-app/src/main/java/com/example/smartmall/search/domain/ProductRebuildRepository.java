package com.example.smartmall.search.domain;

import java.time.LocalDateTime;
import java.util.*;
public interface ProductRebuildRepository {
    boolean mayManage(long actor);
    boolean mayRepair(long actor);
    Optional<ProductRebuildJob> findRequest(long actor,UUID requestId);
    Optional<ProductRebuildJob> find(long id,String namespace);
    List<ProductRebuildJob> list(String namespace,Long beforeId,int limit);
    List<ProductRebuildJob> listRepairs(String namespace,long productId,Long beforeId,int limit);
    Optional<ProductRebuildJob> activeJob(String namespace);
    Optional<ProductRebuildJob> publishedGeneration(String namespace,int generation);
    void configureRepair(long jobId,long productId,long sourceJobId,LocalDateTime now);
    boolean hasItem(long jobId,long productId);
    State lockState(String namespace,int configuredGeneration,int dimensions,LocalDateTime now);
    ProductRebuildJob insert(long id,String jobNo,String namespace,long actor,ProductRebuildCommand command,String requestHash,int targetGeneration,int dimensions,String fingerprint,LocalDateTime now);
    void bind(String namespace,long jobId,int targetGeneration,LocalDateTime now);
    void audit(long actor,String trace,long jobId,String action,String safeJson);
    Optional<ProductRebuildClaim> claim(String namespace,String owner,String token,LocalDateTime now,LocalDateTime until);
    Optional<ProductRebuildJob> lockOwned(ProductRebuildClaim claim,LocalDateTime now);
    boolean heartbeat(ProductRebuildClaim claim,LocalDateTime now,LocalDateTime until);
    void reserveEmbeddingCalls(long jobId,int attempts,LocalDateTime now);
    void checkpoint(long jobId,long productId,long projectedVersion,LocalDateTime now);
    void release(long jobId,boolean ready,LocalDateTime now);
    boolean terminate(String namespace,long jobId,ProductRebuildFailure code,String terminalStatus,LocalDateTime now);
    Optional<ProductRebuildJob> lockJob(long id,String namespace);
    Long publisher(long jobId);
    void beginPublication(long jobId,long actor,LocalDateTime now);
    void reauthorizePublication(long jobId,long actor,LocalDateTime now);
    Optional<ProductPublicationClaim> claimPublication(String namespace,String owner,String token,LocalDateTime now,LocalDateTime until);
    Optional<State> lockPublication(ProductPublicationClaim claim,LocalDateTime now);
    boolean heartbeatPublication(ProductPublicationClaim claim,LocalDateTime now,LocalDateTime until);
    List<Item> items(long jobId,long afterId,int limit,boolean unacknowledgedOnly);
    long itemCount(long jobId);
    void activatePublication(ProductPublicationClaim claim,LocalDateTime now);
    void acknowledgeItem(long jobId,long productId,LocalDateTime now);
    void finishPublication(ProductPublicationClaim claim,LocalDateTime now);
    void deferPublication(ProductPublicationClaim claim,ProductPublicationFailure code,LocalDateTime next,LocalDateTime now);
    record Item(long productId,long projectedVersion) { }
    record State(int activeGeneration,int lastAllocatedGeneration,int dimensions,Long buildingJobId) { }
}
