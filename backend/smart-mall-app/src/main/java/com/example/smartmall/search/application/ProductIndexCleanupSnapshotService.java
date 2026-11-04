package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.*;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.*;

/** SQL-only consistent snapshots; the caller observes Elasticsearch after this transaction ends. */
@Service
public class ProductIndexCleanupSnapshotService {
    private final ProductRebuildRepository repository;
    private final ProductIndexRoutingService routing;
    private final ProductSearchIndexProvisioner indexes;
    private final CurrentPrincipalProvider principals;
    private final Clock clock;
    public ProductIndexCleanupSnapshotService(ProductRebuildRepository repository,ProductIndexRoutingService routing,
            ProductSearchIndexProvisioner indexes,CurrentPrincipalProvider principals,Clock clock){
        this.repository=repository;this.routing=routing;this.indexes=indexes;this.principals=principals;this.clock=clock;
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Snapshot load(Long beforeId,int limit){
        if(beforeId!=null&&beforeId<=0||limit<1||limit>20)throw invalidPage();
        try{
            long actor=authorize();
            var snapshot=collect(actor,repository.list(indexes.configuredContract().indexPrefix(),beforeId,limit+1));
            recheck(actor);return snapshot;
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.REPEATABLE_READ,timeout=5)
    public long currentActor(){return authorize();}
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.REPEATABLE_READ,timeout=5)
    public Snapshot loadTarget(long id){
        if(id<=0)throw invalidTarget();
        try{
            long actor=authorize();
            var found=repository.find(id,indexes.configuredContract().indexPrefix());
            if(found.isEmpty()){recheck(actor);throw notFound();}
            var snapshot=collect(actor,List.of(found.get()));
            recheck(actor);return snapshot;
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Snapshot loadTargetForActor(long actor,long id){
        if(id<=0)throw invalidTarget();
        try{
            authorizeActor(actor);
            var found=repository.find(id,indexes.configuredContract().indexPrefix());
            if(found.isEmpty()){authorizeActor(actor);throw notFound();}
            var snapshot=collect(actor,List.of(found.get()));
            authorizeActor(actor);return snapshot;
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    private Snapshot collect(long actor,List<ProductRebuildJob> jobs){
        var configured=indexes.configuredContract();var route=routing.resolve(configured);var active=repository.activeJob(configured.indexPrefix());verifyBinding(route,active);
        Integer rollback=repository.publishedGeneration(configured.indexPrefix(),route.activeGeneration()).map(ProductRebuildJob::sourceGeneration).filter(g->g!=route.activeGeneration()).orElse(null);
        return new Snapshot(actor,configured,route,active.map(this::intent).orElse(null),rollback,jobs,LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC));
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public void confirm(Snapshot snapshot){
        try{
            if(authorize()!=snapshot.actor())throw conflict();
            check(snapshot);
            recheck(snapshot.actor());
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public void confirmForActor(Snapshot snapshot){
        try{
            authorizeActor(snapshot.actor());
            check(snapshot);
            authorizeActor(snapshot.actor());
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    private void check(Snapshot snapshot){var configured=indexes.configuredContract();
        if(!configured.equals(snapshot.configured()))throw conflict();var route=routing.resolve(configured);var active=repository.activeJob(configured.indexPrefix());verifyBinding(route,active);
        if(!route.equals(snapshot.route())||!Objects.equals(active.map(this::intent).orElse(null),snapshot.intent()))throw conflict();
    }
    private long authorize(){long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        authorizeActor(actor);return actor;}
    private void authorizeActor(long actor){if(actor<=0||!repository.mayManage(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");}
    private Intent intent(ProductRebuildJob j){return new Intent(j.id(),j.status(),j.sourceGeneration(),j.targetGeneration());}
    private void verifyBinding(ProductIndexRoute route,Optional<ProductRebuildJob> active){
        if(active.isEmpty()){if(route.buildingJobId()!=null)throw new IllegalStateException("Index task binding is inconsistent.");return;}
        var j=active.get();if(j.embeddingDimensions()!=route.embeddingDimensions())throw new IllegalStateException("Index task dimensions are inconsistent.");
        if(j.status().equals("PUBLISHING")&&route.activeGeneration()==j.targetGeneration()&&route.buildingJobId()==null)return;
        if(!Set.of("PENDING","BUILDING","READY","PUBLISHING").contains(j.status())||route.activeGeneration()!=j.sourceGeneration()
                ||!Objects.equals(route.buildingJobId(),j.id())||!Objects.equals(route.buildingGeneration(),j.targetGeneration()))throw new IllegalStateException("Index task binding is inconsistent.");
    }
    private void recheck(long actor){if(authorize()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");}
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Index generations changed during preview; refresh and retry.");}
    private ApiException invalidPage(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid index cleanup page.");}
    private ApiException invalidTarget(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup target.");}
    private ApiException notFound(){return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Cleanup source task was not found.");}
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index cleanup preview is temporarily unavailable.");}
    public record Intent(long jobId,String status,int sourceGeneration,int targetGeneration) { }
    public record Snapshot(long actor,ProductSearchIndexContract configured,ProductIndexRoute route,Intent intent,Integer rollbackGeneration,
            List<ProductRebuildJob> jobs,LocalDateTime observedAt){public Snapshot{jobs=List.copyOf(jobs);}}
}
