package com.example.smartmall.search.domain;

import java.time.LocalDateTime;

public record ProductIndexJobRetryResult(
        long jobId,
        String status,
        LocalDateTime nextRetryAt) {
}
