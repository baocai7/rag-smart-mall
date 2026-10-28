package com.example.smartmall.search;

import com.example.smartmall.search.domain.*;
import java.time.*;
import java.util.UUID;
final class ProductRebuildFixtures {
    static final String NS="rebuild-test",HASH="a".repeat(64);
    static final LocalDateTime NOW=LocalDateTime.of(2026,10,27,2,0);
    static ProductRebuildCommand command(){return new ProductRebuildCommand(UUID.fromString("00000000-0000-0000-0000-000000000007"),1,HASH,10,12,"REBUILD");}
    static ProductRebuildJob job(int processed,int reserved,long cursor,int maxProducts,int maxCalls){return new ProductRebuildJob(10,"PR-10",NS,7,"b".repeat(64),1,2,2,HASH,maxProducts,maxCalls,processed,reserved,cursor,"BUILDING",null,"owner","token",NOW.plusSeconds(60),NOW,NOW,null);}
    static ProductRebuildJob status(ProductRebuildJob j,String status,String error){return new ProductRebuildJob(j.id(),j.jobNo(),j.namespace(),j.requestedBy(),j.requestHash(),j.sourceGeneration(),j.targetGeneration(),j.embeddingDimensions(),j.contractFingerprint(),j.maxProducts(),j.maxEmbeddingCalls(),j.processedCount(),j.reservedEmbeddingCalls(),j.scanAfterId(),status,error,j.leaseOwner(),j.leaseToken(),j.leaseUntil(),j.createdAt(),j.startedAt(),j.finishedAt(),j.repairProductId(),j.repairSourceJobId());}
    static ProductRebuildJob repair(ProductRebuildJob j,long productId){return new ProductRebuildJob(j.id(),j.jobNo(),j.namespace(),j.requestedBy(),j.requestHash(),j.sourceGeneration(),j.targetGeneration(),j.embeddingDimensions(),j.contractFingerprint(),j.maxProducts(),j.maxEmbeddingCalls(),j.processedCount(),j.reservedEmbeddingCalls(),j.scanAfterId(),j.status(),j.errorCode(),j.leaseOwner(),j.leaseToken(),j.leaseUntil(),j.createdAt(),j.startedAt(),j.finishedAt(),productId,5L);}
    static ProductRebuildClaim claim(){return new ProductRebuildClaim(job(0,0,0,10,12),"owner","token");}
}
