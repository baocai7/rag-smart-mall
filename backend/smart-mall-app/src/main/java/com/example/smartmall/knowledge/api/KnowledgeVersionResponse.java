package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.domain.KnowledgeVersionSummary;
import java.time.LocalDateTime;

public record KnowledgeVersionResponse(
        String id,
        String sourceId,
        int versionNo,
        String contentHash,
        String status,
        String parserVersion,
        int pageCount,
        int charCount,
        int chunkCount,
        String errorCode,
        String errorMessage,
        LocalDateTime publishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static KnowledgeVersionResponse from(KnowledgeVersionSummary version) {
        return new KnowledgeVersionResponse(
                Long.toUnsignedString(version.id()),
                Long.toUnsignedString(version.sourceId()),
                version.versionNo(),
                version.contentHash(),
                version.status(),
                version.parserVersion(),
                version.pageCount(),
                version.charCount(),
                version.chunkCount(),
                version.errorCode(),
                version.errorMessage(),
                version.publishedAt(),
                version.createdAt(),
                version.updatedAt());
    }
}
