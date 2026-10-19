package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
import com.example.smartmall.search.domain.ProductIndexExecutionException;
import com.example.smartmall.search.domain.ProductIndexFailure;
import com.example.smartmall.search.domain.ProductOutboxClaim;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Process one acquired lease using current catalog facts, never the stale event payload. */
@Service
public class ProductOutboxWorkerService {
    private final CatalogProductIndexQueryService catalog;
    private final ProductOutboxLeaseService leases;
    private final ProductIndexingService indexing;
    private final ProductOutboxCompletionService completion;

    public ProductOutboxWorkerService(CatalogProductIndexQueryService catalog, ProductOutboxLeaseService leases,
            ProductIndexingService indexing, ProductOutboxCompletionService completion) {
        this.catalog = catalog;
        this.leases = leases;
        this.indexing = indexing;
        this.completion = completion;
    }

    @Transactional(propagation = Propagation.NEVER)
    public Result process(ProductOutboxClaim claim, String workerId) {
        return process(claim, workerId, () -> {
            if (Thread.currentThread().isInterrupted()) throw new IllegalStateException("Product indexing was cancelled.");
        });
    }

    @Transactional(propagation = Propagation.NEVER)
    public Result process(ProductOutboxClaim claim, String workerId, Runnable checkLease) {
        if (claim == null || claim.productId() <= 0 || claim.aggregateVersion() < 0
                || !("PRODUCT_UPSERT".equals(claim.eventType()) || "PRODUCT_DELETE".equals(claim.eventType()))) {
            throw new IllegalArgumentException("A valid product outbox claim is required.");
        }
        leases.heartbeat(claim, workerId);
        try {
            checkLease.run();
            var snapshot = catalog.snapshot(claim.productId()).orElseThrow(
                    () -> new ProductIndexExecutionException(ProductIndexFailure.INVALID_PRODUCT_DOCUMENT));
            if (snapshot.version() < claim.aggregateVersion()) {
                throw new ProductIndexExecutionException(ProductIndexFailure.INVALID_PRODUCT_DOCUMENT);
            }
            // A delayed delete after republishing projects the current ON_SALE version.
            // A delayed upsert after off-sale projects a tombstone with the current version.
            checkLease.run();
            var result = indexing.write(snapshot);
            checkLease.run();
            completion.confirm(claim, workerId, result.version(), result.outcome());
            return new Result(Status.CONFIRMED, null);
        } catch (ProductIndexExecutionException exception) {
            checkLease.run();
            leases.fail(claim, workerId, exception.failure());
            return new Result(Status.FAILURE_RECORDED, exception.failure());
        }
        // Lease/database failure propagates; an expired owner must never record false success.
    }

    public enum Status { CONFIRMED, FAILURE_RECORDED }

    public record Result(Status status, ProductIndexFailure failure) { }
}
