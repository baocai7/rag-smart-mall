package com.example.smartmall.search.domain;

import java.time.LocalDateTime;
/** Internal persistence snapshot; HTTP responses must not serialize lease tokens or request hash. */
public record ProductRebuildJob(long id,String jobNo,String namespace,long requestedBy,String requestHash,
        int sourceGeneration,int targetGeneration,int embeddingDimensions,String contractFingerprint,
        int maxProducts,int maxEmbeddingCalls,int processedCount,int reservedEmbeddingCalls,long scanAfterId,
        String status,String errorCode,String leaseOwner,String leaseToken,LocalDateTime leaseUntil,
        LocalDateTime createdAt,LocalDateTime startedAt,LocalDateTime finishedAt,Long repairProductId,Long repairSourceJobId) {
    public ProductRebuildJob {
        if((repairProductId==null)!=(repairSourceJobId==null)||repairProductId!=null&&(repairProductId<=0||repairSourceJobId<=0||repairSourceJobId==id))throw new IllegalArgumentException("Invalid repair provenance.");
    }
    public ProductRebuildJob(long id,String jobNo,String namespace,long requestedBy,String requestHash,
            int sourceGeneration,int targetGeneration,int embeddingDimensions,String contractFingerprint,
            int maxProducts,int maxEmbeddingCalls,int processedCount,int reservedEmbeddingCalls,long scanAfterId,
            String status,String errorCode,String leaseOwner,String leaseToken,LocalDateTime leaseUntil,
            LocalDateTime createdAt,LocalDateTime startedAt,LocalDateTime finishedAt){
        this(id,jobNo,namespace,requestedBy,requestHash,sourceGeneration,targetGeneration,embeddingDimensions,contractFingerprint,
                maxProducts,maxEmbeddingCalls,processedCount,reservedEmbeddingCalls,scanAfterId,status,errorCode,leaseOwner,leaseToken,leaseUntil,createdAt,startedAt,finishedAt,null,null);
    }
    public boolean isRepair(){return repairProductId!=null;}
}
