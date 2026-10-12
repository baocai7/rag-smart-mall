package com.example.smartmall.shared.indexing;

import java.util.List;

/** Cross-module search write payload; it intentionally contains no Elasticsearch types. */
public record KnowledgeIndexWriteRequest(
        String sourceId,
        String versionId,
        String productId,
        int chunkNo,
        Integer pageFrom,
        Integer pageTo,
        String contentHash,
        String content,
        List<Double> embedding) {

    public KnowledgeIndexWriteRequest {
        embedding = List.copyOf(embedding);
    }
}
