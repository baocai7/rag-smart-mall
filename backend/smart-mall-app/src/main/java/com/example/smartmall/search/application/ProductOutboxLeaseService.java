package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.ProductIndexFailure;
import com.example.smartmall.search.domain.ProductOutboxClaim;
import com.example.smartmall.search.domain.ProductOutboxRepository;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Short database transactions only; remote Embedding and ES calls must run outside this service. */
@Service
public class ProductOutboxLeaseService {
    private final ProductOutboxRepository repository;

    public ProductOutboxLeaseService(ProductOutboxRepository repository) {
        this.repository = repository;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<ProductOutboxClaim> claim(String workerId, int limit) {
        workerId = normalizeWorkerId(workerId);
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("limit must be between 1 and 100.");
        }
        LocalDateTime now = now();
        return repository.claimBatch(workerId, limit, 3, now, now.plusSeconds(60));
    }

    @Transactional
    public void heartbeat(ProductOutboxClaim claim, String workerId) {
        requireClaim(claim);
        LocalDateTime now = now();
        if (!repository.heartbeat(claim, normalizeWorkerId(workerId), now, now.plusSeconds(60))) {
            throw new IllegalStateException("Product outbox lease is no longer owned by this worker.");
        }
    }

    @Transactional
    public void fail(ProductOutboxClaim claim, String workerId, ProductIndexFailure failure) {
        requireClaim(claim);
        if (failure == null) {
            throw new IllegalArgumentException("failure must be specified.");
        }
        LocalDateTime now = now();
        LocalDateTime next = now.plusSeconds(Math.min(900, 30L << Math.min(claim.retryCount(), 5)));
        if (!repository.fail(claim, normalizeWorkerId(workerId), failure, now, next)) {
            throw new IllegalStateException("Product outbox lease is no longer owned by this worker.");
        }
    }

    private void requireClaim(ProductOutboxClaim claim) {
        if (claim == null || claim.outboxId() <= 0 || claim.jobId() <= 0
                || claim.leaseToken() == null || claim.leaseToken().isBlank()
                || claim.retryCount() < 0) {
            throw new IllegalArgumentException("A valid product outbox claim is required.");
        }
    }

    private String normalizeWorkerId(String workerId) {
        String normalized = workerId == null ? "" : workerId.trim();
        if (normalized.isEmpty() || normalized.length() > 128) {
            throw new IllegalArgumentException("workerId must contain 1 to 128 characters.");
        }
        return normalized;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
