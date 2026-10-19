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

    public ProductIndexingService(ProductSearchIndexProvisioner provisioner, ProductIndexAssembler assembler,
            ProductIndexStore store) {
        this.provisioner = provisioner;
        this.assembler = assembler;
        this.store = store;
    }

    @Transactional(propagation = Propagation.NEVER)
    public VerifiedWrite write(CatalogProductProjectionSnapshot snapshot) {
        ProductSearchIndexContract contract;
        try { contract = provisioner.provision(); }
        catch (RuntimeException exception) {
            throw failure(ProductIndexFailure.INDEX_UNAVAILABLE);
        }
        ProductIndexDocument document = null;
        if (snapshot.product().isPresent()) {
            try { document = assembler.assemble(snapshot.product().orElseThrow(), contract.embeddingDimensions()); }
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
