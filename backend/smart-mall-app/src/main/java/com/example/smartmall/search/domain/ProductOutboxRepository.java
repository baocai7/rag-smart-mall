package com.example.smartmall.search.domain;

import java.time.LocalDateTime;
import java.util.List;

public interface ProductOutboxRepository {
    List<ProductOutboxClaim> claimBatch(String workerId, int limit, int maxRetries,
            LocalDateTime now, LocalDateTime leaseUntil);

    boolean heartbeat(ProductOutboxClaim claim, String workerId,
            LocalDateTime now, LocalDateTime leaseUntil);

    boolean fail(ProductOutboxClaim claim, String workerId, ProductIndexFailure failure,
            LocalDateTime now, LocalDateTime nextAttemptAt);

    boolean lockOwnedClaim(ProductOutboxClaim claim, String workerId, LocalDateTime now);

    boolean complete(ProductOutboxClaim claim, String workerId, LocalDateTime now);
}
