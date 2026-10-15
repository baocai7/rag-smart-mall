package com.example.smartmall.search.domain;

import java.math.BigInteger;
import java.util.List;

/** One bounded read-only query against the published knowledge alias. */
public record KnowledgeSearchQuery(String text, String sourceId, String productId,
        List<String> activeVersionIds, List<Double> embedding, int limit) {

    private static final BigInteger MAX_ID = new BigInteger("18446744073709551615");

    public KnowledgeSearchQuery {
        text = text == null ? "" : text.strip();
        if (text.length() > 200) {
            throw new IllegalArgumentException("Knowledge query text must be at most 200 characters.");
        }
        sourceId = normalizeId(sourceId, "sourceId");
        productId = normalizeId(productId, "productId");
        if (activeVersionIds == null || activeVersionIds.isEmpty() || activeVersionIds.size() > 10_000
                || activeVersionIds.stream().anyMatch(value -> value == null || value.isBlank()
                    || !value.equals(normalizeId(value, "activeVersionId")))
                || activeVersionIds.stream().distinct().count() != activeVersionIds.size()) {
            throw new IllegalArgumentException("Knowledge search requires unique active version IDs.");
        }
        activeVersionIds = List.copyOf(activeVersionIds);
        if (limit < 1 || limit > 10) {
            throw new IllegalArgumentException("Knowledge query limit must be between 1 and 10.");
        }
        if (embedding != null && embedding.stream().anyMatch(value -> value == null
                || !Double.isFinite(value) || !Float.isFinite(value.floatValue()))) {
            throw new IllegalArgumentException("Knowledge query vector must contain finite float32 numbers.");
        }
        embedding = embedding == null ? List.of() : List.copyOf(embedding);
        if (!embedding.isEmpty() && embedding.stream().allMatch(value -> value.floatValue() == 0)) {
            throw new IllegalArgumentException("Knowledge query vector must be non-zero.");
        }
        if (text.isBlank() == embedding.isEmpty()) {
            throw new IllegalArgumentException("Knowledge query must contain either text or a vector.");
        }
    }

    public boolean vectorQuery() {
        return !embedding.isEmpty();
    }

    public KnowledgeSearchRetriever retriever() {
        return vectorQuery() ? KnowledgeSearchRetriever.KNN : KnowledgeSearchRetriever.BM25;
    }

    public static KnowledgeSearchQuery keyword(String text, String sourceId, String productId,
            List<String> activeVersionIds, int limit) {
        return new KnowledgeSearchQuery(text, sourceId, productId, activeVersionIds, List.of(), limit);
    }

    public static KnowledgeSearchQuery vector(List<Double> embedding, String sourceId, String productId,
            List<String> activeVersionIds, int limit) {
        return new KnowledgeSearchQuery("", sourceId, productId, activeVersionIds, embedding, limit);
    }

    private static String normalizeId(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.strip();
        if (!normalized.matches("[1-9][0-9]{0,19}")
                || new BigInteger(normalized).compareTo(MAX_ID) > 0) {
            throw new IllegalArgumentException(field + " must be an unsigned decimal ID.");
        }
        return normalized;
    }
}
