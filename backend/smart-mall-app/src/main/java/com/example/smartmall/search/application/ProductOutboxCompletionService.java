package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.ProductSearchVersionService;
import com.example.smartmall.search.domain.ProductIndexStore.WriteOutcome;
import com.example.smartmall.search.domain.ProductOutboxClaim;
import com.example.smartmall.search.domain.ProductOutboxRepository;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Confirm verified ES writes and the catalog version in a single short database transaction. */
@Service
public class ProductOutboxCompletionService {
    private final ProductOutboxRepository repository;
    private final ProductSearchVersionService catalog;

    public ProductOutboxCompletionService(ProductOutboxRepository repository, ProductSearchVersionService catalog) {
        this.repository = repository;
        this.catalog = catalog;
    }

    @Transactional
    public void confirm(ProductOutboxClaim claim, String workerId, long appliedVersion, WriteOutcome outcome) {
        if (claim == null || claim.outboxId() <= 0 || claim.jobId() <= 0 || claim.productId() <= 0
                || claim.aggregateVersion() < 0 || claim.leaseToken() == null || claim.leaseToken().isBlank()
                || appliedVersion < claim.aggregateVersion() || appliedVersion == Long.MAX_VALUE || outcome == null) {
            throw new IllegalArgumentException("A valid claim and verified write result are required.");
        }
        String owner = workerId == null ? "" : workerId.trim();
        if (owner.isEmpty() || owner.length() > 128) {
            throw new IllegalArgumentException("workerId must contain 1 to 128 characters.");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (!repository.lockOwnedClaim(claim, owner, now)) { throw leaseConflict(); }
        // STALE means ES already has a newer document. Do not invent its exact confirmed version.
        if (outcome != WriteOutcome.STALE && !catalog.acknowledge(claim.productId(), appliedVersion)) {
            throw new IllegalStateException("Product projection version cannot be confirmed against catalog facts.");
        }
        if (!repository.complete(claim, owner, LocalDateTime.now(ZoneOffset.UTC))) { throw leaseConflict(); }
    }

    private IllegalStateException leaseConflict() {
        return new IllegalStateException("Product outbox lease is no longer owned by this worker.");
    }
}
