package com.example.smartmall.search.domain;

import java.time.LocalDateTime;

public record SearchAnalyticsQuery(
        LocalDateTime from,
        LocalDateTime to,
        String queryFingerprint,
        String outcome,
        String mode,
        int page,
        int size) {
}
