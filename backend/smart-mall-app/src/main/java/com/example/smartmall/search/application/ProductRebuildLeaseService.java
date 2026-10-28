package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class ProductRebuildLeaseService {
    private final ProductRebuildRepository repository;
    private final Clock clock;
    public ProductRebuildLeaseService(ProductRebuildRepository repository,Clock clock){this.repository=repository;this.clock=clock;}
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Optional<ProductRebuildClaim> claim(String namespace,String owner){
        if(owner==null||owner.isBlank()||owner.length()>128)throw new IllegalArgumentException("Invalid rebuild owner.");
        var now=now();return repository.claim(namespace,owner,UUID.randomUUID().toString(),now,now.plusSeconds(60));
    }
    @Transactional
    public boolean heartbeat(ProductRebuildClaim claim){var now=now();return repository.heartbeat(claim,now,now.plusSeconds(60));}
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public boolean reserve(ProductRebuildClaim claim,long productId,int attempts){
        if(productId<=0||attempts<0||attempts>4)throw new IllegalArgumentException("Invalid rebuild reservation.");
        var now=now();var row=repository.lockOwned(claim,now);if(row.isEmpty())return false;var job=row.get();
        if(!ProductRebuildAuthorization.mayExecute(repository,job,job.requestedBy())){repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.REQUESTOR_PERMISSION_REVOKED,"FAILED",now);return false;}
        if(productId<=job.scanAfterId())throw new IllegalStateException("Rebuild cursor did not advance.");
        if(job.processedCount()>=job.maxProducts()){repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.PRODUCT_LIMIT_REACHED,"FAILED",now);return false;}
        if(job.reservedEmbeddingCalls()>job.maxEmbeddingCalls()-attempts){repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.EMBEDDING_LIMIT_REACHED,"FAILED",now);return false;}
        if(attempts>0)repository.reserveEmbeddingCalls(job.id(),attempts,now);return true;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public boolean checkpoint(ProductRebuildClaim claim,long productId,long version){
        if(productId<=0||version<0||version==Long.MAX_VALUE)throw new IllegalArgumentException("Invalid rebuild checkpoint.");
        var now=now();if(repository.lockOwned(claim,now).isEmpty())return false;repository.checkpoint(claim.job().id(),productId,version,now);return true;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public boolean release(ProductRebuildClaim claim,boolean ready){
        var now=now();var row=repository.lockOwned(claim,now);if(row.isEmpty())return false;var job=row.get();
        if(!ProductRebuildAuthorization.mayExecute(repository,job,job.requestedBy())){repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.REQUESTOR_PERMISSION_REVOKED,"FAILED",now);return false;}
        repository.release(job.id(),ready,now);return true;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public boolean fail(ProductRebuildClaim claim,ProductRebuildFailure code){var now=now();if(repository.lockOwned(claim,now).isEmpty())return false;return repository.terminate(claim.job().namespace(),claim.job().id(),code,"FAILED",now);}
    @Transactional(readOnly=true,isolation=Isolation.READ_COMMITTED,timeout=5)
    public boolean repairSourceVerified(ProductRebuildJob job){
        return job.isRepair()&&repository.publishedGeneration(job.namespace(),job.sourceGeneration())
                .filter(source->source.id()==job.repairSourceJobId()&&source.embeddingDimensions()==job.embeddingDimensions()
                        &&Objects.equals(source.contractFingerprint(),job.contractFingerprint())).isPresent();
    }
    @Transactional(readOnly=true,isolation=Isolation.READ_COMMITTED,timeout=5)
    public boolean repairTargetSeen(ProductRebuildJob job){return repository.hasItem(job.id(),job.repairProductId());}
    private LocalDateTime now(){return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);}
}
