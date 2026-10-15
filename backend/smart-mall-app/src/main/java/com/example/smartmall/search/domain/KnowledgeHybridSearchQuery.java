package com.example.smartmall.search.domain;

import java.math.BigInteger;

/** User-facing portion of a bounded knowledge hybrid retrieval request. */
public record KnowledgeHybridSearchQuery(String text, String sourceId, String productId) {
    public KnowledgeHybridSearchQuery {
        text = text == null ? "" : text.strip();
        if (text.isBlank() || text.length() > 200) {
            throw new IllegalArgumentException("Knowledge hybrid query text must contain 1 to 200 characters.");
        }
        sourceId = normalizeId(sourceId, "sourceId");
        productId = normalizeId(productId, "productId");
    }

    public KnowledgeSearchQuery keyword(java.util.List<String> activeVersionIds, int limit) {
        return KnowledgeSearchQuery.keyword(text, sourceId, productId, activeVersionIds, limit);
    }

    public KnowledgeSearchQuery vector(java.util.List<Double> embedding,
            java.util.List<String> activeVersionIds, int limit) {
        return KnowledgeSearchQuery.vector(embedding, sourceId, productId, activeVersionIds, limit);
    }

    private static String normalizeId(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.strip();
        if (!normalized.matches("[1-9][0-9]{0,19}")) {
            throw new IllegalArgumentException(field + " must be an unsigned decimal ID.");
        }
        if (new BigInteger(normalized).compareTo(new BigInteger("18446744073709551615")) > 0) {
            throw new IllegalArgumentException(field + " exceeds the unsigned BIGINT range.");
        }
        return normalized;
    }
}
