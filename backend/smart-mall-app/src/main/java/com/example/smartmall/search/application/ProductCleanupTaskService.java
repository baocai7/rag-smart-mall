package com.example.smartmall.search.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.trace.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.*;

/** SQL-only fenced state changes. No Elasticsearch or model operations may occur here. */
@Service
@Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
public class ProductCleanupTaskService {
    private final ProductCleanupRepository tasks;
    private final ProductRebuildRepository history;
    private final ProductIndexCleanupSnapshotService snapshots;
    private final ProductSearchIndexProvisioner indexes;
    private final Clock clock;
    private final TraceIdGenerator traces;
    public ProductCleanupTaskService(ProductCleanupRepository tasks,ProductRebuildRepository history,ProductIndexCleanupSnapshotService snapshots,ProductSearchIndexProvisioner indexes,Clock clock,TraceIdGenerator traces){this.tasks=tasks;this.history=history;this.snapshots=snapshots;this.indexes=indexes;this.clock=clock;this.traces=traces;}
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Optional<ProductCleanupTask> replay(ProductCleanupCommand c,String hash){
        if(c==null||hash==null||hash.isBlank())throw invalid();
        try{
            long actor=snapshots.currentActor();
            var found=tasks.findRequest(actor,c.requestId());
            recheck(actor);return found.map(t->{same(t,hash);return t;});
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public ProductCleanupTask create(ProductCleanupCommand c,String hash,ProductIndexCleanupService.Review review){
        if(c==null||hash==null||hash.isBlank()||review==null)throw invalid();
        try{
            long actor=snapshots.currentActor();String ns=namespace();if(actor!=review.snapshot().actor()||!tasks.lockNamespace(ns))throw conflict();
            var existing=tasks.findRequest(actor,c.requestId());
            if(existing.isPresent()){same(existing.get(),hash);recheck(actor);return existing.get();}
            var candidate=review.candidate();if(c.sourceJobId()!=review.snapshot().jobs().getFirst().id()||!c.physicalIndex().equals(candidate.physicalIndex())||!c.indexUuid().equals(candidate.indexUuid())||!c.candidateFingerprint().equals(candidate.candidateFingerprint()))throw conflict();
            confirm(review,false);if(tasks.incarnation(ns,candidate.generation(),candidate.indexUuid()).isPresent())throw conflict();
            long id=IdWorker.getId();var now=now();var t=new ProductCleanupTask(id,"PC-"+id,ns,c.sourceJobId(),actor,actor,hash,candidate.generation(),review.snapshot().jobs().getFirst().embeddingDimensions(),candidate.indexUuid(),candidate.candidateFingerprint(),"PENDING",0,0,null,null,null,null,null,now,null,null);
            tasks.insert(t,c.requestId(),now);audit(actor,id,"PRODUCT_INDEX_CLEANUP_REQUESTED","{\"sourceJobId\":\""+c.sourceJobId()+"\",\"generation\":"+t.generation()+",\"indexUuid\":\""+t.indexUuid()+"\"}");
            recheck(actor);return tasks.find(id,ns).orElseThrow();
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    public long authenticatedActor(){return snapshots.currentActor();}
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public ProductCleanupTask detail(long id){
        if(id<=0)throw invalid();
        try{
            long actor=snapshots.currentActor();
            var found=tasks.find(id,namespace());
            recheck(actor);return found.orElseThrow(()->notFound());
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public List<ProductCleanupTask> list(Long cursor,int limit){
        if(cursor!=null&&cursor<=0||limit<1||limit>20)throw invalid();
        try{
            long actor=snapshots.currentActor();
            var rows=tasks.list(namespace(),cursor,limit+1);
            recheck(actor);return rows;
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public ProductCleanupTask cancel(long id){
        if(id<=0)throw invalid();
        try{
            long actor=snapshots.currentActor();
            var found=tasks.lock(id,namespace());
            if(found.isEmpty()){recheck(actor);throw notFound();}
            var row=found.get();
            if(row.status().equals("CANCELLED")){recheck(actor);return row;}
            if(!Set.of("PENDING","DELETING","REVIEW_REQUIRED").contains(row.status())||row.deleteAttempts()!=0)throw conflict();
            tasks.cancel(id,now());
            audit(actor,id,"PRODUCT_INDEX_CLEANUP_CANCELLED","{}");
            recheck(actor);
            return find(id);
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public ProductCleanupTask resume(long id,ProductIndexCleanupService.Review review){
        if(id<=0||review==null)throw invalid();
        try{
            long actor=snapshots.currentActor();if(actor!=review.snapshot().actor()||!tasks.lockNamespace(namespace()))throw conflict();
            var found=tasks.lock(id,namespace());
            if(found.isEmpty()){recheck(actor);throw notFound();}
            var row=found.get();
            if(!Set.of("REVIEW_REQUIRED","CANCELLED").contains(row.status())||row.sourceJobId()!=review.snapshot().jobs().getFirst().id())throw conflict();
            confirm(review,false);if(!row.indexUuid().equals(review.candidate().indexUuid())||!row.index().physicalIndexName().equals(review.candidate().physicalIndex()))throw conflict();
            tasks.resume(id,actor,review.candidate().candidateFingerprint(),now());
            audit(actor,id,"PRODUCT_INDEX_CLEANUP_REAUTHORIZED","{\"generation\":"+row.generation()+"}");
            recheck(actor);return find(id);
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    public Optional<ProductCleanupClaim> claim(String owner){if(owner==null||owner.isBlank()||owner.length()>128)throw invalid();var now=now();return tasks.claim(namespace(),owner,UUID.randomUUID().toString(),now,now.plusSeconds(60));}
    public boolean heartbeat(ProductCleanupClaim c){var now=now();return tasks.heartbeat(c,now,now.plusSeconds(60));}
    public boolean permit(ProductCleanupClaim claim,ProductIndexCleanupService.Review review){
        if(!tasks.lockNamespace(namespace()))throw conflict();var row=tasks.owned(claim,now());if(row.isEmpty())return false;var t=row.get();
        if(t.retryAttempts()>=3||t.deleteAttempts()==Integer.MAX_VALUE){required(t,ProductCleanupFailure.DELETE_RETRY_LIMIT);return false;}
        if(t.authorizedBy()!=review.snapshot().actor()||t.sourceJobId()!=review.snapshot().jobs().getFirst().id())throw conflict();confirm(review,true);
        if(!review.candidate().indexUuid().equals(t.indexUuid())||review.candidate().generation()!=t.generation())throw conflict();
        tasks.attempt(t.id(),now());audit(t.authorizedBy(),t.id(),"PRODUCT_INDEX_CLEANUP_DELETE_ATTEMPT","{\"generation\":"+t.generation()+",\"attempt\":"+(t.deleteAttempts()+1)+"}");return true;
    }
    public boolean complete(ProductCleanupClaim c,ProductIndexRemoval.Result outcome){var row=tasks.owned(c,now());if(row.isEmpty())return false;tasks.complete(c.task().id(),outcome,now());audit(row.get().authorizedBy(),c.task().id(),"PRODUCT_INDEX_CLEANUP_COMPLETED","{\"outcome\":\""+outcome.name()+"\",\"deleteAttempts\":"+row.get().deleteAttempts()+"}");return true;}
    public boolean reviewRequired(ProductCleanupClaim c,ProductCleanupFailure reason){var row=tasks.owned(c,now());if(row.isEmpty())return false;required(row.get(),reason);return true;}
    public boolean defer(ProductCleanupClaim c,ProductCleanupFailure code){if(tasks.owned(c,now()).isEmpty())return false;tasks.defer(c.task().id(),code.name(),now().plusSeconds(30),now());return true;}
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Optional<ProductCleanupTask> reconciliationReplay(long id,String hash){
        if(id<=0||hash==null||hash.isBlank())throw invalid();
        try{
            long actor=snapshots.currentActor();
            var found=tasks.find(id,namespace());
            if(found.isEmpty()){recheck(actor);throw notFound();}
            var t=found.get();
            if(!t.status().equals("COMPLETED")){recheck(actor);return Optional.empty();}
            validateReconciliationReplay(t,hash);
            recheck(actor);return Optional.of(t);
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public ProductCleanupTask reconcile(ProductCleanupTask observed,ProductIndexInventory.Observation observation,String hash){
        if(observed==null||observation==null||hash==null||hash.isBlank())throw invalid();
        try{
            long actor=snapshots.currentActor();
            var found=tasks.lock(observed.id(),namespace());
            if(found.isEmpty()){recheck(actor);throw notFound();}
            var row=found.get();
            if(row.status().equals("COMPLETED")){validateReconciliationReplay(row,hash);recheck(actor);return row;}
            if(!Set.of("REVIEW_REQUIRED","CANCELLED").contains(row.status())||!row.equals(observed)||observation.present()&&row.indexUuid().equals(observation.indexUuid()))throw conflict();
            tasks.complete(row.id(),ProductIndexRemoval.Result.ABSENT_CONFIRMED,now());
            String observedUuid=observation.present()?"\""+observation.indexUuid()+"\"":"null";
            audit(actor,row.id(),"PRODUCT_INDEX_CLEANUP_RECONCILED","{\"scope\":\"ORIGINAL_UUID\",\"reason\":\""+(observation.present()?"UUID_REPLACED":"INDEX_ABSENT")+"\",\"observedIndexUuid\":"+observedUuid+",\"confirmationHash\":\""+hash+"\",\"reservedDeleteAttempts\":"+row.deleteAttempts()+"}");
            recheck(actor);return find(row.id());
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    private void validateReconciliationReplay(ProductCleanupTask row,String hash){if(!"ABSENT_CONFIRMED".equals(row.outcome())||tasks.reconciliationHash(row.id()).filter(hash::equals).isEmpty())throw conflict();}
    private void required(ProductCleanupTask t,ProductCleanupFailure reason){tasks.review(t.id(),reason.name(),now());audit(t.authorizedBy(),t.id(),"PRODUCT_INDEX_CLEANUP_REVIEW_REQUIRED","{\"reason\":\""+reason.name()+"\"}");}
    private void confirm(ProductIndexCleanupService.Review review,boolean worker){if(worker)snapshots.confirmForActor(review.snapshot());else snapshots.confirm(review.snapshot());var original=review.snapshot().jobs().getFirst();var locked=history.lockJob(original.id(),namespace()).orElseThrow(()->conflict());if(!locked.equals(original)||!review.candidate().eligible())throw conflict();}
    private void same(ProductCleanupTask t,String hash){if(!t.namespace().equals(namespace())||!t.requestHash().equals(hash))throw conflict();}
    private ProductCleanupTask find(long id){return tasks.find(id,namespace()).orElseThrow(()->notFound());}
    private String namespace(){return indexes.configuredContract().indexPrefix();}
    private LocalDateTime now(){return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);}
    private void audit(long actor,long id,String action,String json){tasks.audit(actor,TraceContext.currentTraceId().orElseGet(traces::next),id,action,json);}
    private void recheck(long actor){if(snapshots.currentActor()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");}
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Cleanup task, index identity or generations changed; refresh and retry.");}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup task request.");}
    private ApiException notFound(){return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Cleanup task was not found.");}
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index cleanup admission is temporarily unavailable.");}
}
