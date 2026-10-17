package com.example.smartmall.rag.domain;

/** A redacted ranked candidate returned by one retriever in the current trace. */
public record RetrievalHitSnapshot(
        String retrieverType,
        int rankNo,
        Long chunkId,
        Long sourceId,
        Long knowledgeVersionId,
        Long productId,
        double score,
        boolean selectedForPrompt,
        Integer pageNo,
        String contentHash,
        String metadataJson) {
}
