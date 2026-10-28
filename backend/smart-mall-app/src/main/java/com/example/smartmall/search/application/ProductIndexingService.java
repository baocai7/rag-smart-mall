package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot;
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.search.domain.ProductIndexDocument;
import com.example.smartmall.search.domain.ProductIndexExecutionException;
import com.example.smartmall.search.domain.ProductIndexFailure;
import com.example.smartmall.search.domain.ProductIndexStore;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Remote calls and read-back happen without any catalog/job database transaction. */
@Service
public class ProductIndexingService {
    private final ProductSearchIndexProvisioner provisioner;
    private final ProductIndexAssembler assembler;
    private final ProductIndexStore store;
    private final ProductIndexRoutingService routing;
    private final com.example.smartmall.search.domain.ProductIndexReuseReader reuse;

    public ProductIndexingService(ProductSearchIndexProvisioner provisioner, ProductIndexAssembler assembler,
            ProductIndexStore store, ProductIndexRoutingService routing, com.example.smartmall.search.domain.ProductIndexReuseReader reuse) {
        this.provisioner = provisioner;
        this.assembler = assembler;
        this.store = store;
        this.routing = routing;
        this.reuse = java.util.Objects.requireNonNull(reuse);
    }

    @Transactional(propagation = Propagation.NEVER)
    public VerifiedWrite write(CatalogProductProjectionSnapshot snapshot) {
        final ProductSearchIndexContract configured;
        final com.example.smartmall.search.domain.ProductIndexRoute route;
        final ProductSearchIndexContract active;
        try {
            configured = provisioner.configuredContract();
            route = routing.resolve(configured);
            active = provisioner.provisionVersion(route.activeGeneration());
        } catch (RuntimeException exception) { throw failure(ProductIndexFailure.INDEX_UNAVAILABLE); }
        ProductSearchIndexContract building = null;
        if (route.buildingGeneration() != null) {
            try { building = provisioner.provisionVersion(route.buildingGeneration()); }
            catch (RuntimeException exception) {
                if (!routing.abandonUnpublishedBuilding(configured, route)) throw failure(ProductIndexFailure.INDEX_UNAVAILABLE);
            }
        }
        // Generate one vector, then write the building generation first. Any update
        // visible in the old active generation has therefore also reached the new one.
        var document = assemble(snapshot, active.embeddingDimensions());
        if (building != null) {
            try { writeTo(building, snapshot, document); }
            catch (ProductIndexExecutionException exception) {
                if (exception.failure() != ProductIndexFailure.INDEX_UNAVAILABLE
                        || !routing.abandonUnpublishedBuilding(configured, route)) throw exception;
            }
        }
        return writeTo(active, snapshot, document);
    }

    /** Background rebuild target only; admission, lease and cost checks belong to its executor. */
    @Transactional(propagation = Propagation.NEVER)
    public VerifiedWrite writeInto(CatalogProductProjectionSnapshot snapshot, int generation) {
        final ProductSearchIndexContract contract;
        try { contract = provisioner.provisionVersion(generation); }
        catch (RuntimeException exception) { throw failure(ProductIndexFailure.INDEX_UNAVAILABLE); }
        return writeTo(contract, snapshot, assemble(snapshot, contract.embeddingDimensions()));
    }

    /** Copy current SQL metadata and a verified same-contract source vector, without model calls. */
    @Transactional(propagation = Propagation.NEVER)
    public VerifiedWrite reuseInto(CatalogProductProjectionSnapshot snapshot,int sourceGeneration,int targetGeneration){
        final ProductSearchIndexContract source,target;
        try{source=provisioner.verifyVersion(sourceGeneration);target=provisioner.provisionVersion(targetGeneration);}
        catch(RuntimeException exception){throw new com.example.smartmall.search.domain.ProductIndexReuseException(
                com.example.smartmall.search.domain.ProductRebuildFailure.REPAIR_SOURCE_UNAVAILABLE);}
        var document=snapshot.product().isEmpty()?null:reuse.readVerified(source,Long.toString(snapshot.productId()),snapshot.version(),
                vector->assembler.assembleWithVector(snapshot.product().orElseThrow(),target.embeddingDimensions(),vector));
        return writeTo(target,snapshot,document);
    }

    private ProductIndexDocument assemble(CatalogProductProjectionSnapshot snapshot, int dimensions) {
        ProductIndexDocument document = null;
        if (snapshot.product().isPresent()) {
            try { document = assembler.assemble(snapshot.product().orElseThrow(), dimensions); }
            catch (com.example.smartmall.shared.error.RateLimitException exception) {
                throw failure(ProductIndexFailure.MODEL_DAILY_CALL_LIMIT);
            }
            catch (EmbeddingQuotaExhaustedException exception) { throw failure(ProductIndexFailure.MODEL_QUOTA_EXHAUSTED); }
            catch (EmbeddingDimensionMismatchException exception) {
                throw failure(ProductIndexFailure.EMBEDDING_DIMENSION_MISMATCH);
            }
            catch (IllegalArgumentException exception) { throw failure(ProductIndexFailure.INVALID_PRODUCT_DOCUMENT); }
            catch (RuntimeException exception) { throw failure(ProductIndexFailure.EMBEDDING_UNAVAILABLE); }
        }
        return document;
    }

    private VerifiedWrite writeTo(ProductSearchIndexContract contract, CatalogProductProjectionSnapshot snapshot,
            ProductIndexDocument document) {
        try {
            var outcome = document == null
                    ? store.delete(contract, Long.toString(snapshot.productId()), snapshot.version())
                    : store.upsert(contract, document);
            return new VerifiedWrite(snapshot.version(), outcome);
        } catch (IllegalArgumentException exception) { throw failure(ProductIndexFailure.INVALID_PRODUCT_DOCUMENT); }
        catch (RuntimeException exception) {
            throw failure(ProductIndexFailure.INDEX_UNAVAILABLE);
        }
    }

    private ProductIndexExecutionException failure(ProductIndexFailure failure) {
        return new ProductIndexExecutionException(failure);
    }

    public record VerifiedWrite(long version, ProductIndexStore.WriteOutcome outcome) { }
}
