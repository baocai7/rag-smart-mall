package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.shared.error.*;
import java.time.*;
import java.util.concurrent.*;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@ConditionalOnProperty(prefix="smart-mall.search.product-cleanup",name="enabled",havingValue="true")
public class ProductCleanupExecutor {
    private static final Logger LOG=LoggerFactory.getLogger(ProductCleanupExecutor.class);
    private final ProductCleanupTaskService tasks;private final ProductIndexCleanupService previews;private final ProductIndexInventory inventory;private final ProductIndexRemoval removal;private final ProductSearchIndexProvisioner indexes;private final ProductCleanupProperties properties;private final ScheduledExecutorService heartbeat;private final Clock clock;
    public ProductCleanupExecutor(ProductCleanupTaskService tasks,ProductIndexCleanupService previews,ProductIndexInventory inventory,ProductIndexRemoval removal,ProductSearchIndexProvisioner indexes,ProductCleanupProperties properties,@Qualifier("productCleanupHeartbeatScheduler")ScheduledExecutorService heartbeat,Clock clock){this.tasks=tasks;this.previews=previews;this.inventory=inventory;this.removal=removal;this.indexes=indexes;this.properties=properties;this.heartbeat=heartbeat;this.clock=clock;}
    @Transactional(propagation=Propagation.NEVER)
    public void execute(ProductCleanupClaim claim){
        if(!indexes.configuredContract().indexPrefix().equals(claim.task().namespace()))throw new IllegalArgumentException("Cleanup namespace does not belong to this worker.");
        boolean attempted=claim.task().deleteAttempts()>0;var monitor=new Monitor(claim,Thread.currentThread());var ticker=heartbeat.scheduleWithFixedDelay(monitor::tick,properties.heartbeatIntervalMs(),properties.heartbeatIntervalMs(),TimeUnit.MILLISECONDS);
        try{
            monitor.check();var t=claim.task();var observed=inventory.inspect(t.index());monitor.check();
            // Reconcile an already absent exact target without asking a revoked actor to authorize a new action.
            if(!observed.present()){tasks.complete(claim,ProductIndexRemoval.Result.ABSENT_CONFIRMED);return;}
            if(!t.indexUuid().equals(observed.indexUuid())){tasks.reviewRequired(claim,ProductCleanupFailure.INDEX_IDENTITY_OR_ALIAS_CHANGED);return;}
            var review=previews.reviewForActor(t.authorizedBy(),t.sourceJobId());monitor.check();
            if(!review.candidate().eligible()){tasks.reviewRequired(claim,ProductCleanupFailure.CANDIDATE_NO_LONGER_ELIGIBLE);return;}
            if(!tasks.permit(claim,review))return;attempted=true;monitor.check();var result=removal.remove(t.index(),t.indexUuid());monitor.check();tasks.complete(claim,result);
        }catch(RuntimeException e){
            monitor.close();if(!monitor.lost&&!Thread.currentThread().isInterrupted()){
                try{
                    if(e instanceof ProductIndexRemoval.Protected)tasks.reviewRequired(claim,ProductCleanupFailure.INDEX_IDENTITY_OR_ALIAS_CHANGED);
                    else if(e instanceof ApiException api&&api.errorCode()==ErrorCode.ACCESS_DENIED)tasks.reviewRequired(claim,ProductCleanupFailure.PERMISSION_REVOKED);
                    else if(e instanceof ApiException api&&(api.errorCode()==ErrorCode.RESOURCE_NOT_FOUND||api.errorCode()==ErrorCode.STATE_CONFLICT))tasks.reviewRequired(claim,ProductCleanupFailure.CANDIDATE_NO_LONGER_ELIGIBLE);
                    else tasks.defer(claim,monitor.timedOut?ProductCleanupFailure.WORKER_TIMEOUT:attempted?ProductCleanupFailure.DELETE_OUTCOME_UNKNOWN:ProductCleanupFailure.DEPENDENCY_UNAVAILABLE);
                }catch(RuntimeException unavailable){LOG.warn("product_cleanup_state_unconfirmed taskId={}",claim.task().id());}
            }
        }finally{monitor.close();ticker.cancel(false);}
    }
    private final class Monitor{
        final ProductCleanupClaim claim;final Thread thread;final Instant deadline=clock.instant().plus(properties.maxRunTime());boolean closed,ownInterrupt;volatile boolean lost,timedOut;
        Monitor(ProductCleanupClaim c,Thread t){claim=c;thread=t;}
        synchronized void tick(){if(closed)return;try{renew();}catch(RuntimeException e){ownInterrupt=true;thread.interrupt();}}
        synchronized void check(){if(lost||timedOut||thread.isInterrupted())throw new IllegalStateException("Cleanup execution stopped.");renew();}
        void renew(){if(!clock.instant().isBefore(deadline)){timedOut=true;throw new IllegalStateException("Cleanup deadline reached.");}try{if(!tasks.heartbeat(claim)){lost=true;throw new IllegalStateException("Cleanup lease lost.");}}catch(RuntimeException e){lost=true;throw new IllegalStateException("Cleanup heartbeat could not be confirmed.");}}
        synchronized void close(){closed=true;if(ownInterrupt){Thread.interrupted();ownInterrupt=false;}}
    }
}
