package com.example.smartmall.search.domain;

import java.time.LocalDateTime;

/** A fencing token identifies this lease acquisition, even if a worker name is reused. */
public record ProductOutboxClaim(long outboxId, String eventId, long jobId,
        long productId, long aggregateVersion, String eventType, int retryCount,
        String leaseToken, LocalDateTime leaseUntil) {
}
