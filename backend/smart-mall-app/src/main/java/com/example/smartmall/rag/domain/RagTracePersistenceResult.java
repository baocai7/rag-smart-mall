package com.example.smartmall.rag.domain;

/** Identifiers and counts returned after one atomic observability write. */
public record RagTracePersistenceResult(String traceId, long tracePk, int hitCount, int citationCount) {
}
