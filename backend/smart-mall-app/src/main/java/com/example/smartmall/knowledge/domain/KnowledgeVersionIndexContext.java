package com.example.smartmall.knowledge.domain;

/** Stable MySQL metadata required to build one version's ES chunk documents. */
public record KnowledgeVersionIndexContext(long versionId, long sourceId, Long productId) {

    public KnowledgeVersionIndexContext {
        if (versionId <= 0 || sourceId <= 0) {
            throw new IllegalArgumentException("versionId and sourceId must be positive.");
        }
        if (productId != null && productId <= 0) {
            throw new IllegalArgumentException("productId must be positive when supplied.");
        }
    }
}
