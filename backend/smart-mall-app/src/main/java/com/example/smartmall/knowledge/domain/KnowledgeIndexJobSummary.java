package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;

public record KnowledgeIndexJobSummary(
        long id,
        String jobNo,
        long versionId,
        String stage,
        String status,
        int progressPercent,
        int retryCount,
        int maxRetry,
        String errorCode,
        String errorMessage,
        LocalDateTime startedAt,
        LocalDateTime finishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
