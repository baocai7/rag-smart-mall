package com.example.smartmall.rag.domain;

import java.time.LocalDateTime;

/** Persistable trace fields. Unlike TraceSnapshot, this record never carries the raw query. */
public record RagTraceRecord(
        String traceId,
        byte[] queryHash,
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

    public RagTraceRecord {
        queryHash = queryHash == null ? null : queryHash.clone();
    }

    @Override
    public byte[] queryHash() {
        return queryHash == null ? null : queryHash.clone();
    }
}
