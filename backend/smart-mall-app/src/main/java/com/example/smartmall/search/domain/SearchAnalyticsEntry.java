package com.example.smartmall.search.domain;

import java.time.LocalDateTime;

public record SearchAnalyticsEntry(
        long id,
        String queryFingerprint,
        String outcome,
        String mode,
        long hitCount,
        long total,
        int latencyMs,
        String traceId,
        LocalDateTime createdAt) {
}
