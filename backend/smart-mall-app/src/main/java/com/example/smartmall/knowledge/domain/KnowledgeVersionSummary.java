package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;

public record KnowledgeVersionSummary(
        long id,
        long sourceId,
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
}
