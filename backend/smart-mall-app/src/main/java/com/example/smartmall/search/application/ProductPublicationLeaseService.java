package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
import com.example.smartmall.catalog.application.ProductSearchVersionService;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/** Short, fenced SQL transactions. Alias/network work belongs to the executor. */
@Service
public class ProductPublicationLeaseService {
    private final ProductRebuildRepository repository;
    private final ProductSearchVersionService versions;
    private final CatalogProductIndexQueryService catalog;
    private final TraceIdGenerator traces;
    private final Clock clock;
    public ProductPublicationLeaseService(ProductRebuildRepository repository,ProductSearchVersionService versions,
            CatalogProductIndexQueryService catalog,TraceIdGenerator traces,Clock clock){
        this.repository=repository;this.versions=versions;this.catalog=catalog;this.traces=traces;this.clock=clock;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    public Optional<ProductPublicationClaim> claim(String namespace,String owner){
        if(owner==null||owner.isBlank()||owner.length()>128)throw new IllegalArgumentException("Invalid publication owner.");
        var now=now();return repository.claimPublication(namespace,owner,UUID.randomUUID().toString(),now,now.plusSeconds(60));
    }
    @Transactional(timeout=5)
    public boolean heartbeat(ProductPublicationClaim claim){var now=now();return repository.heartbeatPublication(claim,now,now.plusSeconds(60));}
    @Transactional(readOnly=true,timeout=5)
    public List<ProductRebuildRepository.Item> items(long jobId,long afterId){return List.copyOf(repository.items(jobId,afterId,100,false));}
    @Transactional(readOnly=true,timeout=5)
    public boolean manifestMatches(ProductRebuildJob job){return repository.itemCount(job.id())==job.processedCount();}
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    public boolean permitSwitch(ProductPublicationClaim claim){
        var state=repository.lockPublication(claim,now());
        return state.isPresent()&&state.get().activeGeneration()==claim.job().sourceGeneration()
                &&ProductRebuildAuthorization.mayExecute(repository,claim.job(),claim.publishedBy());
    }
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    public boolean activate(ProductPublicationClaim claim){
        var now=now();var state=repository.lockPublication(claim,now);if(state.isEmpty())return false;
        // Actual alias already targets the new generation. Revocation must not prevent safety reconciliation.
        if(state.get().activeGeneration()==claim.job().sourceGeneration())repository.activatePublication(claim,now);
        return true;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    public boolean acknowledgeBatch(ProductPublicationClaim claim){
        var now=now();var state=repository.lockPublication(claim,now);
        if(state.isEmpty()||state.get().activeGeneration()!=claim.job().targetGeneration())return false;
        var batch=repository.items(claim.job().id(),0,20,true);
        for(var item:batch){
            var current=catalog.projectionVersion(item.productId());
            if(current.isEmpty())repository.audit(claim.publishedBy(),traces.next(),claim.job().id(),"PRODUCT_REBUILD_ITEM_ABSENT","{\"productId\":\""+item.productId()+"\",\"projectedVersion\":"+item.projectedVersion()+"}");
            else if(!versions.acknowledge(item.productId(),item.projectedVersion()))throw new IllegalStateException("Catalog projection could not be safely acknowledged.");
            repository.acknowledgeItem(claim.job().id(),item.productId(),now);
        }
        if(!repository.items(claim.job().id(),0,1,true).isEmpty())return false;
        repository.finishPublication(claim,now);
        repository.audit(claim.publishedBy(),traces.next(),claim.job().id(),"PRODUCT_REBUILD_PUBLISHED","{\"targetGeneration\":"+claim.job().targetGeneration()+",\"processedProducts\":"+claim.job().processedCount()+"}");
        return true;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    public void defer(ProductPublicationClaim claim,ProductPublicationFailure code){
        var now=now();if(repository.lockPublication(claim,now).isPresent())repository.deferPublication(claim,code,now.plusSeconds(30),now);
    }
    private LocalDateTime now(){return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);}
}
