package com.example.smartmall.rag.domain;

import java.time.LocalDateTime;

/** Redacted request-level facts that are safe to persist for RAG observability. */
public record TraceSnapshot(
        String traceId,
        String queryText,
        Long sessionId,
        Long userId,
        Long userMessageId,
        Long assistantMessageId,
        String route,
        String status,
        Long chatModelProfileId,
        Long embeddingModelProfileId,
        Long promptVersionId,
        String indexVersion,
        int retrievalTopK,
        int evidenceCount,
        int toolCount,
        int retrievalMs,
        int toolMs,
        int firstTokenMs,
        int generationMs,
        int totalMs,
        int inputTokens,
        int outputTokens,
        String errorCode,
        LocalDateTime createdAt,
        LocalDateTime completedAt) {
}
