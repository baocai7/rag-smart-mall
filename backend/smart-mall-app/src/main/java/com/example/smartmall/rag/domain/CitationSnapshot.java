package com.example.smartmall.rag.domain;

/** An answer citation snapshot. It intentionally stores no live document body. */
public record CitationSnapshot(
        Long sourceId,
        Long knowledgeVersionId,
        Long chunkId,
        Long productId,
        int ordinal,
        Integer pageNo,
        String sourceTitleSnapshot,
        Integer sourceVersionSnapshot,
        String quoteSnapshot) {
}
