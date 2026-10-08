package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;

public record KnowledgeSourceSummary(
        long id,
        String sourceCode,
        Long productId,
        String sourceType,
        String title,
        String description,
        String status,
        int version,
        long versionCount,
        Integer activeVersionNo,
        LocalDateTime updatedAt) {
}
