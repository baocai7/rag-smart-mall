package com.example.smartmall.search.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.*;

/** Rebuild application boundary with fresh database authority, idempotency and transactional audit. */
@Service
public class ProductRebuildService {
    private final ProductRebuildRepository repository;
    private final CatalogProductIndexQueryService catalog;
    private final ProductIndexRoutingService routes;
    private final ProductSearchIndexProvisioner indexes;
    private final ProductSearchIndexProperties indexProperties;
    private final EmbeddingContractDescriptor embeddings;
    private final ProductRebuildProperties properties;
    private final CurrentPrincipalProvider principals;
    private final TraceIdGenerator traceIds;
    private final Clock clock;
    public ProductRebuildService(ProductRebuildRepository repository,CatalogProductIndexQueryService catalog,
            ProductIndexRoutingService routes,ProductSearchIndexProvisioner indexes,ProductSearchIndexProperties indexProperties,
            EmbeddingContractDescriptor embeddings,ProductRebuildProperties properties,CurrentPrincipalProvider principals,TraceIdGenerator traceIds,Clock clock){
        this.repository=repository;this.catalog=catalog;this.routes=routes;this.indexes=indexes;this.indexProperties=indexProperties;this.embeddings=embeddings;this.properties=properties;this.principals=principals;this.traceIds=traceIds;this.clock=clock;
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public RebuildPreview preview(){
        try{
            long actor=authorize();requireEnabled();
            var configured=indexes.configuredContract();var route=routes.resolve(configured);var model=contract(configured);var counts=counts();
            var result=new RebuildPreview(route.activeGeneration(),model.fingerprint(),configured.embeddingDimensions(),counts.products(),counts.potentiallySearchableProducts(),model.maximumAttempts(),upperCalls(counts.potentiallySearchableProducts(),model.maximumAttempts()),10000,40000);
            recheck(actor);return result;
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public RebuildView request(ProductRebuildCommand command){
        if(command==null)throw invalid();
        try{
            long actor=authorize();
            var configured=indexes.configuredContract();String hash=requestHash(actor,configured.indexPrefix(),command);
            var existing=repository.findRequest(actor,command.requestId());
            if(existing.isPresent()){
                var replayed=replay(existing.get(),configured.indexPrefix(),hash);
                recheck(actor);return replayed;
            }
            requireEnabled();configured.requireProvisionable();var model=contract(configured);
            var state=repository.lockState(configured.indexPrefix(),configured.version(),configured.embeddingDimensions(),now());
            // A concurrent same-key request may have committed while namespace locking waited.
            existing=repository.findRequest(actor,command.requestId());
            if(existing.isPresent()){
                var replayed=replay(existing.get(),configured.indexPrefix(),hash);
                recheck(actor);return replayed;
            }
            if(state.activeGeneration()!=command.expectedActiveGeneration() || state.dimensions()!=configured.embeddingDimensions()
                    || !model.fingerprint().equals(command.expectedContractFingerprint()) || state.buildingJobId()!=null || state.lastAllocatedGeneration()==Integer.MAX_VALUE)throw conflict();
            var counts=counts();if(counts.products()>command.maxProducts() || upperCalls(counts.potentiallySearchableProducts(),model.maximumAttempts())>command.maxEmbeddingCalls())throw new ApiException(ErrorCode.VALIDATION_FAILED,"Confirmed rebuild limits do not cover the current catalog upper bound.");
            long id=IdWorker.getId();int target=state.lastAllocatedGeneration()+1;
            var job=repository.insert(id,"PR-"+id,configured.indexPrefix(),actor,command,hash,target,configured.embeddingDimensions(),model.fingerprint(),now());
            repository.bind(configured.indexPrefix(),id,target,now());
            repository.audit(actor,trace(),id,"PRODUCT_REBUILD_REQUESTED","{\"sourceGeneration\":"+job.sourceGeneration()+",\"targetGeneration\":"+target+",\"maxProducts\":"+job.maxProducts()+",\"maxEmbeddingCalls\":"+job.maxEmbeddingCalls()+"}");
            recheck(actor);return view(job);
        }catch(DuplicateKeyException e){throw conflict();}catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public RepairPreview previewRepair(long productId){
        return previewRepairFor(productId,false);
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public RepairPreview previewScopedRepair(long productId){
        return previewRepairFor(productId,true);
    }
    private RepairPreview previewRepairFor(long productId,boolean scoped){
        if(productId<=0)throw invalid();
        try{
            long actor=scoped?authorizeRepair():authorize();
            requireEnabled();
            var configured=indexes.configuredContract();var route=routes.resolve(configured);var model=contract(configured);
            verifiedRepairSource(configured.indexPrefix(),route.activeGeneration(),model.fingerprint(),configured.embeddingDimensions());
            var product=catalog.snapshot(productId);
            var counts=counts();
            if(scoped)recheckRepair(actor);else recheck(actor);
            var found=product.orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Repair product was not found."));
            return new RepairPreview(Long.toString(productId),route.activeGeneration(),model.fingerprint(),configured.embeddingDimensions(),counts.products(),found.product().isPresent(),model.maximumAttempts(),found.product().isPresent()?model.maximumAttempts():0,10000,4);
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public RebuildView requestRepair(ProductRepairCommand command){
        return requestRepairFor(command,false);
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public RebuildView requestScopedRepair(ProductRepairCommand command){
        return requestRepairFor(command,true);
    }
    private RebuildView requestRepairFor(ProductRepairCommand command,boolean scoped){
        if(command==null)throw invalid();
        try{
            long actor=scoped?authorizeRepair():authorize();
            var configured=indexes.configuredContract();String hash=repairHash(actor,configured.indexPrefix(),command);
            var existing=repository.findRequest(actor,command.requestId());
            if(existing.isPresent()){
                var replayed=replay(existing.get(),configured.indexPrefix(),hash);
                if(scoped)recheckRepair(actor);else recheck(actor);return replayed;
            }
            requireEnabled();configured.requireProvisionable();var model=contract(configured);
            var state=repository.lockState(configured.indexPrefix(),configured.version(),configured.embeddingDimensions(),now());
            existing=repository.findRequest(actor,command.requestId());
            if(existing.isPresent()){
                var replayed=replay(existing.get(),configured.indexPrefix(),hash);
                if(scoped)recheckRepair(actor);else recheck(actor);return replayed;
            }
            if(state.activeGeneration()!=command.expectedActiveGeneration()||state.dimensions()!=configured.embeddingDimensions()||state.buildingJobId()!=null
                    ||state.lastAllocatedGeneration()==Integer.MAX_VALUE||!model.fingerprint().equals(command.expectedContractFingerprint()))throw conflict();
            var source=verifiedRepairSource(configured.indexPrefix(),state.activeGeneration(),model.fingerprint(),configured.embeddingDimensions());
            var product=catalog.snapshot(command.productId());
            if(product.isEmpty()){
                if(scoped)recheckRepair(actor);else recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Repair product was not found.");
            }
            if(counts().products()>command.maxProducts()||(product.get().product().isPresent()&&model.maximumAttempts()>command.maxEmbeddingCalls()))
                throw new ApiException(ErrorCode.VALIDATION_FAILED,"Confirmed repair limits do not cover the catalog copy and selected product calls.");
            long id=IdWorker.getId();int target=state.lastAllocatedGeneration()+1;
            var allocation=new ProductRebuildCommand(command.requestId(),command.expectedActiveGeneration(),command.expectedContractFingerprint(),command.maxProducts(),command.maxEmbeddingCalls(),"REBUILD");
            repository.insert(id,"PR-"+id,configured.indexPrefix(),actor,allocation,hash,target,configured.embeddingDimensions(),model.fingerprint(),now());
            repository.configureRepair(id,command.productId(),source.id(),now());repository.bind(configured.indexPrefix(),id,target,now());
            repository.audit(actor,trace(),id,"PRODUCT_REPAIR_REQUESTED","{\"productId\":\""+command.productId()+"\",\"sourceGeneration\":"+state.activeGeneration()+",\"targetGeneration\":"+target+",\"maxEmbeddingCalls\":"+command.maxEmbeddingCalls()+"}");
            if(scoped)recheckRepair(actor);else recheck(actor);
            return view(repository.find(id,configured.indexPrefix()).orElseThrow());
        }catch(DuplicateKeyException e){throw conflict();}catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    private ProductRebuildJob verifiedRepairSource(String namespace,int generation,String fingerprint,int dimensions){
        return repository.publishedGeneration(namespace,generation).filter(j->Objects.equals(j.contractFingerprint(),fingerprint)&&j.embeddingDimensions()==dimensions)
                .orElseThrow(()->new ApiException(ErrorCode.STATE_CONFLICT,"Repair requires a published generation with the current model contract; complete a full rebuild first."));
    }
    private String repairHash(long actor,String namespace,ProductRepairCommand command){
        try{String value="REPAIR|"+actor+"|"+namespace+"|"+command.productId()+"|"+command.expectedActiveGeneration()+"|"+command.expectedContractFingerprint()+"|"+command.maxProducts()+"|"+command.maxEmbeddingCalls();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable.");}
    }
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexRepairPreview")
    public record RepairPreview(String productId,int activeGeneration,String contractFingerprint,int dimensions,long products,boolean targetIndexable,
            int maximumAttemptsPerProduct,long maximumCallReservation,int maximumProductsLimit,int maximumEmbeddingCallLimit) { }

    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public RebuildPage list(Long beforeId,int limit){
        if(beforeId!=null&&beforeId<=0||limit<1||limit>50)throw invalid();
        try{
            long actor=authorize();
            var rows=repository.list(indexes.configuredContract().indexPrefix(),beforeId,limit+1);
            var items=rows.stream().limit(limit).map(ProductRebuildService::view).toList();
            var result=new RebuildPage(items,rows.size()>limit?items.getLast().id():null);
            recheck(actor);return result;
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductRebuildPage")
    public record RebuildPage(List<RebuildView> items,String nextCursor) { }

    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public RebuildPage listRepairs(long productId,Long beforeId,int limit){
        if(productId<=0||beforeId!=null&&beforeId<=0||limit<1||limit>20)throw invalid();
        try{
            long actor=authorizeRepair();
            var rows=repository.listRepairs(indexes.configuredContract().indexPrefix(),productId,beforeId,limit+1);
            var items=rows.stream().limit(limit).map(ProductRebuildService::view).toList();
            var result=new RebuildPage(items,rows.size()>limit?items.getLast().id():null);
            recheckRepair(actor);return result;
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public RebuildView detailRepair(long productId,long jobId){
        if(productId<=0||jobId<=0)throw invalid();
        try{
            long actor=authorizeRepair();
            var found=repository.find(jobId,indexes.configuredContract().indexPrefix());
            recheckRepair(actor);
            var job=found.orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found."));
            requireScope(job,productId);return view(job);
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }

    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public RebuildView detail(long jobId){
        if(jobId<=0)throw invalid();
        try{
            long actor=authorize();
            var found=repository.find(jobId,indexes.configuredContract().indexPrefix());
            recheck(actor);
            return view(found.orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found.")));
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public RebuildView cancel(long jobId){
        if(jobId<=0)throw invalid();
        try{
            long actor=authorize();
            var prefix=indexes.configuredContract().indexPrefix();
            var found=repository.find(jobId,prefix);
            if(found.isEmpty()){recheck(actor);throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found.");}
            var job=found.get();
            repository.lockState(job.namespace(),job.sourceGeneration(),job.embeddingDimensions(),now());
            job=repository.find(jobId,prefix).orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found."));
            if("CANCELLED".equals(job.status())){recheck(actor);return view(job);}
            if(!repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.CANCELLED_BY_ADMIN,"CANCELLED",now()))throw conflict();
            repository.audit(actor,trace(),job.id(),"PRODUCT_REBUILD_CANCELLED","{\"targetGeneration\":"+job.targetGeneration()+"}");
            recheck(actor);
            return view(repository.find(jobId,prefix).orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found.")));
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public RebuildView cancelRepair(long productId,long jobId){
        if(productId<=0||jobId<=0)throw invalid();
        try{
            long actor=authorizeRepair();
            var prefix=indexes.configuredContract().indexPrefix();
            var found=repository.find(jobId,prefix);
            if(found.isEmpty()){recheckRepair(actor);throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found.");}
            var job=found.get();
            requireScope(job,productId);
            repository.lockState(job.namespace(),job.sourceGeneration(),job.embeddingDimensions(),now());
            job=repository.find(jobId,prefix).orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found."));
            requireScope(job,productId);
            if("CANCELLED".equals(job.status())){recheckRepair(actor);return view(job);}
            if(!repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.CANCELLED_BY_OPERATOR,"CANCELLED",now()))throw conflict();
            repository.audit(actor,trace(),job.id(),"PRODUCT_REPAIR_CANCELLED","{\"targetGeneration\":"+job.targetGeneration()+"}");
            recheckRepair(actor);
            return view(repository.find(jobId,prefix).orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found.")));
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public RebuildView requestPublication(long jobId,ProductRebuildPublishCommand command){
        if(jobId<=0||command==null)throw invalid();
        try{
            long actor=authorize();
            var prefix=indexes.configuredContract().indexPrefix();
            var found=repository.find(jobId,prefix);
            if(found.isEmpty()){recheck(actor);throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found.");}
            var job=found.get();
            var state=repository.lockState(job.namespace(),job.sourceGeneration(),job.embeddingDimensions(),now());
            job=repository.lockJob(jobId,job.namespace()).orElse(null);
            if(job==null){recheck(actor);throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found.");}
            if(job.sourceGeneration()!=command.sourceGeneration()||job.targetGeneration()!=command.targetGeneration()||!Objects.equals(job.contractFingerprint(),command.contractFingerprint()))throw conflict();
            if("PUBLISHED".equals(job.status())){recheck(actor);return view(job);}
            if("PUBLISHING".equals(job.status())){
                var previous=repository.publisher(job.id());
                if(previous==null)throw conflict();
                if(ProductRebuildAuthorization.mayExecute(repository,job,previous)){recheck(actor);return view(job);}
                requireEnabled();var model=contract(indexes.configuredContract());
                if(!model.fingerprint().equals(job.contractFingerprint()))throw conflict();
                repository.reauthorizePublication(job.id(),actor,now());
                repository.audit(actor,trace(),job.id(),"PRODUCT_REBUILD_PUBLICATION_REAUTHORIZED","{\"targetGeneration\":"+job.targetGeneration()+"}");
                recheck(actor);return view(find(jobId));
            }
            requireEnabled();var configured=indexes.configuredContract();var model=contract(configured);
            if(!"READY".equals(job.status())||state.activeGeneration()!=job.sourceGeneration()||!Objects.equals(state.buildingJobId(),job.id())
                    ||state.dimensions()!=job.embeddingDimensions()||!model.fingerprint().equals(job.contractFingerprint())
                    ||repository.itemCount(job.id())!=job.processedCount())throw conflict();
            repository.beginPublication(job.id(),actor,now());
            repository.audit(actor,trace(),job.id(),"PRODUCT_REBUILD_PUBLISH_REQUESTED","{\"sourceGeneration\":"+job.sourceGeneration()+",\"targetGeneration\":"+job.targetGeneration()+"}");
            recheck(actor);return view(find(jobId));
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public RebuildView requestRepairPublication(long productId,long jobId,ProductRebuildPublishCommand command){
        if(productId<=0||jobId<=0||command==null)throw invalid();
        try{
            long actor=authorizeRepair();
            var prefix=indexes.configuredContract().indexPrefix();
            var found=repository.find(jobId,prefix);
            if(found.isEmpty()){recheckRepair(actor);throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found.");}
            var job=found.get();
            requireScope(job,productId);
            var state=repository.lockState(job.namespace(),job.sourceGeneration(),job.embeddingDimensions(),now());
            job=repository.lockJob(jobId,job.namespace()).orElse(null);
            if(job==null){recheckRepair(actor);throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found.");}
            requireScope(job,productId);
            if(job.sourceGeneration()!=command.sourceGeneration()||job.targetGeneration()!=command.targetGeneration()||!Objects.equals(job.contractFingerprint(),command.contractFingerprint()))throw conflict();
            if("PUBLISHED".equals(job.status())){recheckRepair(actor);return view(job);}
            if("PUBLISHING".equals(job.status())){
                var previous=repository.publisher(job.id());
                if(previous==null)throw conflict();
                if(ProductRebuildAuthorization.mayExecute(repository,job,previous)){recheckRepair(actor);return view(job);}
                requireEnabled();var model=contract(indexes.configuredContract());
                if(!model.fingerprint().equals(job.contractFingerprint()))throw conflict();
                repository.reauthorizePublication(job.id(),actor,now());
                repository.audit(actor,trace(),job.id(),"PRODUCT_REPAIR_PUBLICATION_REAUTHORIZED","{\"targetGeneration\":"+job.targetGeneration()+"}");
                recheckRepair(actor);return view(find(jobId));
            }
            requireEnabled();var configured=indexes.configuredContract();var model=contract(configured);
            if(!"READY".equals(job.status())||state.activeGeneration()!=job.sourceGeneration()||!Objects.equals(state.buildingJobId(),job.id())
                    ||state.dimensions()!=job.embeddingDimensions()||!model.fingerprint().equals(job.contractFingerprint())
                    ||repository.itemCount(job.id())!=job.processedCount())throw conflict();
            repository.beginPublication(job.id(),actor,now());
            repository.audit(actor,trace(),job.id(),"PRODUCT_REPAIR_PUBLISH_REQUESTED","{\"sourceGeneration\":"+job.sourceGeneration()+",\"targetGeneration\":"+job.targetGeneration()+"}");
            recheckRepair(actor);return view(find(jobId));
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }

    private ProductRebuildJob find(long id){if(id<=0)throw invalid();return repository.find(id,indexes.configuredContract().indexPrefix()).orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found."));}
    private ProductRebuildJob findScoped(long id,Long productId){var job=find(id);requireScope(job,productId);return job;}
    private void requireScope(ProductRebuildJob job,Long productId){
        if(productId!=null){if(productId<=0)throw invalid();if(!job.isRepair()||!productId.equals(job.repairProductId()))throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found.");}
    }
    private RebuildView replay(ProductRebuildJob job,String namespace,String hash){if(!namespace.equals(job.namespace())||!MessageDigest.isEqual(job.requestHash().getBytes(StandardCharsets.US_ASCII),hash.getBytes(StandardCharsets.US_ASCII)))throw conflict();return view(job);}
    private EmbeddingContractDescriptor.Contract contract(ProductSearchIndexContract configured){var model=embeddings.describe(indexProperties.analyzer());if(!model.configured()||!Objects.equals(model.dimensions(),configured.embeddingDimensions()))throw unavailable();return model;}
    private CatalogProductIndexQueryService.ProjectionCounts counts(){var counts=catalog.projectionCounts();if(counts.products()<0||counts.potentiallySearchableProducts()<0||counts.potentiallySearchableProducts()>counts.products())throw unavailable();return counts;}
    private long upperCalls(long count,int attempts){try{return Math.multiplyExact(count,(long)attempts);}catch(ArithmeticException e){return Long.MAX_VALUE;}}
    private void recheck(long actor){if(authorize()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");}
    private void recheckRepair(long actor){if(authorizeRepair()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current product repair permission is required.");}
    private long authorize(){long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();try{if(!repository.mayManage(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");return actor;}catch(DataAccessException|IllegalStateException|IllegalArgumentException e){throw unavailable();}}
    private long authorizeRepair(){long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();try{if(!repository.mayRepair(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Current product repair permission is required.");return actor;}catch(DataAccessException|IllegalStateException|IllegalArgumentException e){throw unavailable();}}
    private void requireEnabled(){if(!properties.enabled())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product rebuild execution is not enabled.");}
    private String requestHash(long actor,String namespace,ProductRebuildCommand c){try{String text=actor+"|"+namespace+"|"+c.expectedActiveGeneration()+"|"+c.expectedContractFingerprint()+"|"+c.maxProducts()+"|"+c.maxEmbeddingCalls()+"|REBUILD";return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable.");}}
    private String trace(){return TraceContext.currentTraceId().orElseGet(traceIds::next);}
    private LocalDateTime now(){return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);}
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Rebuild request, generation or state changed; refresh and retry.");}
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid rebuild request.");}
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product rebuild admission is temporarily unavailable.");}
    public static RebuildView view(ProductRebuildJob j){String code=j.errorCode();if(code!=null&&!"BUILDING_INDEX_UNAVAILABLE".equals(code)){try{ProductRebuildFailure.valueOf(code);}catch(IllegalArgumentException e){try{ProductPublicationFailure.valueOf(code);}catch(IllegalArgumentException unknown){code="REBUILD_FAILED";}}}return new RebuildView(Long.toString(j.id()),j.jobNo(),j.status(),j.sourceGeneration(),j.targetGeneration(),j.embeddingDimensions(),j.maxProducts(),j.maxEmbeddingCalls(),j.processedCount(),j.reservedEmbeddingCalls(),j.contractFingerprint(),code,j.createdAt(),j.startedAt(),j.finishedAt(),j.isRepair()?"PRODUCT_REPAIR":"FULL_REBUILD",j.repairProductId()==null?null:Long.toString(j.repairProductId()));}
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductRebuildPreview")
    public record RebuildPreview(int activeGeneration,String contractFingerprint,int dimensions,long products,long potentiallySearchableProducts,int maximumAttemptsPerProduct,long maximumCallReservation,int maximumProductsLimit,int maximumEmbeddingCallLimit) { }
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductRebuildView")
    public record RebuildView(String id,String jobNo,String status,int sourceGeneration,int targetGeneration,int dimensions,int maxProducts,int maxEmbeddingCalls,int processedProducts,int reservedEmbeddingCalls,String contractFingerprint,String errorCode,LocalDateTime createdAt,LocalDateTime startedAt,LocalDateTime finishedAt,String operation,String repairProductId) { }
}
