package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
import java.time.LocalDateTime;

public record KnowledgeSourceResponse(
        String id,
        String sourceCode,
        String productId,
        String sourceType,
        String title,
        String description,
        String status,
        int version,
        long versionCount,
        Integer activeVersionNo,
        LocalDateTime updatedAt) {

    public static KnowledgeSourceResponse from(KnowledgeSourceSummary source) {
        return new KnowledgeSourceResponse(
                Long.toUnsignedString(source.id()),
                source.sourceCode(),
                source.productId() == null ? null : Long.toUnsignedString(source.productId()),
                source.sourceType(),
                source.title(),
                source.description(),
                source.status(),
                source.version(),
                source.versionCount(),
                source.activeVersionNo(),
                source.updatedAt());
    }
}
