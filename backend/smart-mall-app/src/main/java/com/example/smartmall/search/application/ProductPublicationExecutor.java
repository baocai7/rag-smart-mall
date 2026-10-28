package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import java.time.*;
import java.util.Objects;
import java.util.concurrent.*;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
public class ProductPublicationExecutor {
    private static final Logger LOG=LoggerFactory.getLogger(ProductPublicationExecutor.class);
    private final ProductPublicationLeaseService leases;
    private final ProductIndexPublication publication;
    private final CatalogProductIndexQueryService catalog;
    private final ProductSearchIndexProvisioner indexes;
    private final ProductSearchIndexProperties indexProperties;
    private final EmbeddingContractDescriptor embeddings;
    private final ProductRebuildProperties properties;
    private final ScheduledExecutorService heartbeat;
    private final Clock clock;
    public ProductPublicationExecutor(ProductPublicationLeaseService leases,ProductIndexPublication publication,
            CatalogProductIndexQueryService catalog,ProductSearchIndexProvisioner indexes,ProductSearchIndexProperties indexProperties,
            EmbeddingContractDescriptor embeddings,ProductRebuildProperties properties,
            @Qualifier("productRebuildHeartbeatScheduler")ScheduledExecutorService heartbeat,Clock clock){
        this.leases=leases;this.publication=publication;this.catalog=catalog;this.indexes=indexes;this.indexProperties=indexProperties;
        this.embeddings=embeddings;this.properties=properties;this.heartbeat=heartbeat;this.clock=clock;
    }
    @Transactional(propagation=Propagation.NEVER)
    public void execute(ProductPublicationClaim claim){
        if(!indexes.configuredContract().indexPrefix().equals(claim.job().namespace()))throw new IllegalArgumentException("Publication namespace does not belong to this worker.");
        var monitor=new Monitor(claim,Thread.currentThread());
        var task=heartbeat.scheduleWithFixedDelay(monitor::tick,properties.heartbeatIntervalMs(),properties.heartbeatIntervalMs(),TimeUnit.MILLISECONDS);
        try{
            monitor.check();var job=claim.job();var alias=publication.inspect(job);
            if(alias==ProductIndexPublication.AliasState.CONFLICT)throw rejected(ProductPublicationFailure.PUBLISH_ALIAS_CONFLICT);
            if(alias==ProductIndexPublication.AliasState.SOURCE){
                var contract=embeddings.describe(indexProperties.analyzer());
                if(!Objects.equals(contract.dimensions(),job.embeddingDimensions())||!Objects.equals(contract.fingerprint(),job.contractFingerprint()))
                    throw rejected(ProductPublicationFailure.PUBLISH_CONTRACT_CHANGED);
                publication.verifyTarget(job);verifyCoverage(job,monitor);
                monitor.check();if(!leases.permitSwitch(claim))throw rejected(ProductPublicationFailure.PUBLISH_PERMISSION_REVOKED);
                publication.switchAlias(job);monitor.check();
                if(publication.inspect(job)!=ProductIndexPublication.AliasState.TARGET)throw rejected(ProductPublicationFailure.PUBLISH_ALIAS_CONFLICT);
            }
            // TARGET is proof that an earlier attempt switched ES. Finish even if provider settings or publisher role changed.
            monitor.check();if(!leases.activate(claim))return;
            while(true){monitor.check();if(leases.acknowledgeBatch(claim))return;}
        }catch(RuntimeException e){
            monitor.close();
            if(!monitor.lost&&!Thread.currentThread().isInterrupted()){
                var code=monitor.timedOut?ProductPublicationFailure.PUBLISH_BATCH_TIMEOUT:
                        e instanceof Rejected rejected?rejected.code:ProductPublicationFailure.PUBLISH_DEPENDENCY_UNAVAILABLE;
                boolean deferred=false;try{leases.defer(claim,code);deferred=true;}catch(RuntimeException unavailable){/* Unknown SQL outcome retains PUBLISHING for lease recovery. */}
                LOG.warn("product_publication_deferred jobId={} code={} transactionReturned={}",claim.job().id(),code,deferred);
            }
        }finally{monitor.close();task.cancel(false);}
    }
    private void verifyCoverage(ProductRebuildJob job,Monitor monitor){
        if(job.processedCount()>job.maxProducts()||job.reservedEmbeddingCalls()>job.maxEmbeddingCalls()||!leases.manifestMatches(job))throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
        long cursor=0;int total=0;
        while(true){
            monitor.check();var page=leases.items(job.id(),cursor);if(page.isEmpty())break;
            total+=page.size();if(total>job.maxProducts())throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
            if(!publication.covers(job,page.stream().map(i->new ProductIndexPublication.Requirement(i.productId(),i.projectedVersion(),null)).toList()))throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
            long next=page.getLast().productId();if(next<=cursor)throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);cursor=next;
        }
        if(total!=job.processedCount())throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
        cursor=0;int currentRows=0;
        // New rows after READY may be present through normal dual-write; validate them without generating vectors.
        // Confirmed maxProducts caps paid backfill. The live verification pass has its own fixed 10k bound.
        while(true){
            monitor.check();var page=catalog.publicationRequirements(cursor,20);if(page.isEmpty())return;
            currentRows+=page.size();if(currentRows>10000)throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
            if(!publication.covers(job,page.stream().map(v->new ProductIndexPublication.Requirement(v.productId(),v.version(),v.indexable())).toList()))throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
            long next=page.getLast().productId();if(next<=cursor)throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);cursor=next;
        }
    }
    private Rejected rejected(ProductPublicationFailure code){return new Rejected(code);}
    private static final class Rejected extends RuntimeException {private static final long serialVersionUID=1L;final ProductPublicationFailure code;Rejected(ProductPublicationFailure code){super(code.name());this.code=code;}}
    private final class Monitor {
        final ProductPublicationClaim claim;final Thread thread;final Instant deadline=clock.instant().plus(properties.maxBatchRunTime());
        boolean closed,ownInterrupt;volatile boolean lost,timedOut;
        Monitor(ProductPublicationClaim claim,Thread thread){this.claim=claim;this.thread=thread;}
        synchronized void tick(){if(closed)return;try{renew();}catch(RuntimeException e){ownInterrupt=true;thread.interrupt();}}
        synchronized void check(){if(lost||timedOut||thread.isInterrupted())throw new IllegalStateException("Publication lease stopped.");renew();}
        void renew(){
            if(!clock.instant().isBefore(deadline)){timedOut=true;throw new IllegalStateException("Publication time bound reached.");}
            try{if(!leases.heartbeat(claim)){lost=true;throw new IllegalStateException("Publication lease lost.");}}
            catch(RuntimeException e){lost=true;throw new IllegalStateException("Publication heartbeat could not be confirmed.");}
        }
        synchronized void close(){closed=true;if(ownInterrupt){Thread.interrupted();ownInterrupt=false;}}
    }
}
