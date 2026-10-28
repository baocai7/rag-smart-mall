package com.example.smartmall.search.domain;
import java.time.LocalDateTime;
public record ProductCleanupTask(long id,String taskNo,String namespace,long sourceJobId,long requestedBy,long authorizedBy,String requestHash,
        int generation,int dimensions,String indexUuid,String previewHash,String status,int deleteAttempts,int retryAttempts,String outcome,String errorCode,
        String owner,String token,LocalDateTime leaseUntil,LocalDateTime createdAt,LocalDateTime startedAt,LocalDateTime finishedAt){
    public ProductSearchIndexContract index(){return new ProductSearchIndexContract(namespace,generation,dimensions);}
}
