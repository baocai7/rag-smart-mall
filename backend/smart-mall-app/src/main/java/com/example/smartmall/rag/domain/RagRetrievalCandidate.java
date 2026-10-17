package com.example.smartmall.rag.domain;

/** Request-local candidate evidence; content is used for citation validation and is never persisted. */
public record RagRetrievalCandidate(RetrievalHitSnapshot hit, String content, String sourceTitle, Integer sourceVersion) {
}
