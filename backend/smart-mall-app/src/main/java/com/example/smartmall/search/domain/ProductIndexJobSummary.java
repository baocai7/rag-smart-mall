package com.example.smartmall.search.domain;

import java.time.LocalDateTime;

public record ProductIndexJobSummary(
        long id,
        String jobNo,
        String jobType,
        long productId,
        Long outboxEventId,
        String stage,
        String status,
        int progressPercent,
        int retryCount,
        int maxRetry,
        Long targetVersion,
        String errorCode,
        String errorMessage,
        LocalDateTime startedAt,
        LocalDateTime finishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
