package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import java.time.*;
import java.util.concurrent.*;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
public class ProductRebuildExecutor {
    private static final Logger LOG=LoggerFactory.getLogger(ProductRebuildExecutor.class);
    private final ProductRebuildLeaseService leases;
    private final CatalogProductIndexQueryService catalog;
    private final ProductIndexingService indexing;
    private final ProductSearchIndexProvisioner indexes;
    private final ProductSearchIndexProperties indexProperties;
    private final EmbeddingContractDescriptor embeddings;
    private final ProductRebuildProperties properties;
    private final ScheduledExecutorService heartbeat;
    private final Clock clock;
    public ProductRebuildExecutor(ProductRebuildLeaseService leases,CatalogProductIndexQueryService catalog,ProductIndexingService indexing,
            ProductSearchIndexProvisioner indexes,ProductSearchIndexProperties indexProperties,EmbeddingContractDescriptor embeddings,
            ProductRebuildProperties properties,@Qualifier("productRebuildHeartbeatScheduler")ScheduledExecutorService heartbeat,Clock clock){
        this.leases=leases;this.catalog=catalog;this.indexing=indexing;this.indexes=indexes;this.indexProperties=indexProperties;this.embeddings=embeddings;this.properties=properties;this.heartbeat=heartbeat;this.clock=clock;
    }
    @Transactional(propagation=Propagation.NEVER)
    public void execute(ProductRebuildClaim claim){
        if(!indexes.configuredContract().indexPrefix().equals(claim.job().namespace()))throw new IllegalArgumentException("Rebuild namespace does not belong to this worker.");
        var monitor=new Monitor(claim,Thread.currentThread());var task=heartbeat.scheduleWithFixedDelay(monitor::tick,properties.heartbeatIntervalMs(),properties.heartbeatIntervalMs(),TimeUnit.MILLISECONDS);
        try{
            monitor.check();var model=embeddings.describe(indexProperties.analyzer());var job=claim.job();
            if(!model.fingerprint().equals(job.contractFingerprint())||!java.util.Objects.equals(model.dimensions(),job.embeddingDimensions())){leases.fail(claim,ProductRebuildFailure.CONTRACT_CHANGED);return;}
            if(!model.configured()){leases.fail(claim,ProductRebuildFailure.INDEX_OR_MODEL_UNAVAILABLE);return;}
            if(job.isRepair()){
                if(!leases.repairSourceVerified(job)){leases.fail(claim,ProductRebuildFailure.REPAIR_SOURCE_CONTRACT_UNVERIFIED);return;}
                try{indexes.verifyVersion(job.sourceGeneration());}catch(RuntimeException e){leases.fail(claim,ProductRebuildFailure.REPAIR_SOURCE_UNAVAILABLE);return;}
            }
            indexes.provisionVersion(job.targetGeneration());monitor.check();
            var ids=catalog.scanProductIds(job.scanAfterId(),properties.batchSize()+1);long cursor=job.scanAfterId();
            for(long id:ids.stream().limit(properties.batchSize()).toList()){
                monitor.check();var snapshot=catalog.snapshot(id);
                if(snapshot.isEmpty()){leases.fail(claim,ProductRebuildFailure.CATALOG_ROW_DISAPPEARED);return;}
                boolean regenerate=!job.isRepair()||id==job.repairProductId();
                int reservation=regenerate&&snapshot.get().product().isPresent()?model.maximumAttempts():0;
                if(!leases.reserve(claim,id,reservation))return;
                monitor.check();var result=regenerate?indexing.writeInto(snapshot.get(),job.targetGeneration()):indexing.reuseInto(snapshot.get(),job.sourceGeneration(),job.targetGeneration());monitor.check();
                if(!leases.checkpoint(claim,id,result.version()))return;cursor=id;
            }
            boolean ready=ids.size()<=properties.batchSize()&&catalog.scanProductIds(cursor,1).isEmpty();monitor.check();if(ready&&job.isRepair()&&!leases.repairTargetSeen(job)){leases.fail(claim,ProductRebuildFailure.REPAIR_TARGET_DISAPPEARED);return;}leases.release(claim,ready);
        }catch(RuntimeException e){
            monitor.close();
            if(!monitor.lost&&!Thread.currentThread().isInterrupted()){
                ProductRebuildFailure code=monitor.timedOut?ProductRebuildFailure.BUILD_BATCH_TIMEOUT:failure(e);
                boolean recorded=leases.fail(claim,code);LOG.warn("product_rebuild_failed jobId={} code={} recorded={}",claim.job().id(),code,recorded);
            }
        }finally{monitor.close();task.cancel(false);}
    }
    private ProductRebuildFailure failure(RuntimeException e){
        if(e instanceof ProductIndexReuseException reuse)return reuse.failure();
        if(e instanceof ProductIndexExecutionException index)return switch(index.failure()){
            case MODEL_DAILY_CALL_LIMIT->ProductRebuildFailure.MODEL_DAILY_CALL_LIMIT;
            case MODEL_QUOTA_EXHAUSTED->ProductRebuildFailure.MODEL_QUOTA_EXHAUSTED;
            case EMBEDDING_DIMENSION_MISMATCH->ProductRebuildFailure.EMBEDDING_DIMENSION_MISMATCH;
            default->ProductRebuildFailure.INDEX_OR_MODEL_UNAVAILABLE;
        };
        return ProductRebuildFailure.INDEX_OR_MODEL_UNAVAILABLE;
    }
    private final class Monitor {
        final ProductRebuildClaim claim;final Thread thread;final Instant deadline=clock.instant().plus(properties.maxBatchRunTime());boolean closed,ownInterrupt;volatile boolean lost,timedOut;
        Monitor(ProductRebuildClaim claim,Thread thread){this.claim=claim;this.thread=thread;}
        synchronized void tick(){if(closed)return;try{renew();}catch(RuntimeException e){ownInterrupt=true;thread.interrupt();}}
        synchronized void check(){if(lost||timedOut||thread.isInterrupted())throw new IllegalStateException("Rebuild lease stopped.");renew();}
        void renew(){if(!clock.instant().isBefore(deadline)){timedOut=true;throw new IllegalStateException("Rebuild batch time bound reached.");}try{if(!leases.heartbeat(claim)){lost=true;throw new IllegalStateException("Rebuild lease lost.");}}catch(RuntimeException e){lost=true;throw new IllegalStateException("Rebuild heartbeat could not be confirmed.");}}
        synchronized void close(){closed=true;if(ownInterrupt){Thread.interrupted();ownInterrupt=false;}}
    }
}
