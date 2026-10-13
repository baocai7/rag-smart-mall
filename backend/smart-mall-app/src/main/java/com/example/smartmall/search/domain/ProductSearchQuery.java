package com.example.smartmall.search.domain;

import java.math.BigDecimal;
import java.util.List;

/** One bounded retriever query. Hybrid orchestration invokes BM25 and kNN separately. */
public record ProductSearchQuery(
        String text,
        String categoryId,
        String brandId,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        boolean onlyInStock,
        int page,
        int pageSize,
        List<Double> embedding,
        ProductSearchSort sort,
        String brandName) {

    public static final int MAX_RESULT_WINDOW = 10_000;
    public static final int VECTOR_CANDIDATE_WINDOW = 100;

    public ProductSearchQuery {
        sort = sort == null ? ProductSearchSort.RELEVANCE : sort;
        text = text == null ? "" : text.trim();
        if (text.length() > 200) {
            throw new IllegalArgumentException("text must be at most 200 characters.");
        }
        categoryId = normalizeId(categoryId, "categoryId");
        brandId = normalizeId(brandId, "brandId");
        brandName = brandName == null || brandName.isBlank() ? null : brandName.trim();
        if (brandName != null && (brandName.length() > 128 || brandId != null)) {
            throw new IllegalArgumentException("brandName must be at most 128 characters and cannot accompany brandId.");
        }
        if (!validPrice(minPrice) || !validPrice(maxPrice)) {
            throw new IllegalArgumentException("price bounds must be non-negative amounts with at most two decimals.");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new IllegalArgumentException("minPrice must not exceed maxPrice.");
        }
        if (page < 1 || page > MAX_RESULT_WINDOW) {
            throw new IllegalArgumentException("page must be between 1 and 10000.");
        }
        if (pageSize < 1 || pageSize > 100) {
            throw new IllegalArgumentException("pageSize must be between 1 and 100.");
        }
        if (embedding != null && embedding.stream().anyMatch(value -> value == null
                || !Double.isFinite(value) || !Float.isFinite(value.floatValue()))) {
            throw new IllegalArgumentException("embedding must contain finite float32 numbers.");
        }
        embedding = embedding == null ? List.of() : List.copyOf(embedding);
        if (!embedding.isEmpty() && embedding.stream().allMatch(value -> value.floatValue() == 0)) {
            throw new IllegalArgumentException("embedding must be a non-zero vector for cosine search.");
        }
        if (text.isBlank() && embedding.isEmpty()) {
            throw new IllegalArgumentException("text or embedding is required.");
        }
        if (!text.isBlank() && !embedding.isEmpty()) {
            throw new IllegalArgumentException("Each retriever query must contain either text or a vector.");
        }
        if (!embedding.isEmpty() && sort != ProductSearchSort.RELEVANCE) {
            throw new IllegalArgumentException("Vector candidates must retain relevance order; sort after fusion.");
        }
        int window = embedding.isEmpty() ? MAX_RESULT_WINDOW : VECTOR_CANDIDATE_WINDOW;
        if ((long) page * pageSize > window) {
            throw new IllegalArgumentException("Query exceeds its shallow result window of " + window + ".");
        }
    }

    public ProductSearchQuery(String text, String categoryId, String brandId, BigDecimal minPrice,
            BigDecimal maxPrice, boolean onlyInStock, int page, int pageSize, List<Double> embedding) {
        this(text, categoryId, brandId, minPrice, maxPrice, onlyInStock, page, pageSize, embedding,
                ProductSearchSort.RELEVANCE, null);
    }

    public ProductSearchQuery(String text, String categoryId, String brandId, BigDecimal minPrice,
            BigDecimal maxPrice, boolean onlyInStock, int page, int pageSize, List<Double> embedding,
            ProductSearchSort sort) {
        this(text, categoryId, brandId, minPrice, maxPrice, onlyInStock, page, pageSize, embedding, sort, null);
    }

    public int offset() {
        return (page - 1) * pageSize;
    }

    private static String normalizeId(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (!normalized.matches("[1-9][0-9]*")) {
            throw new IllegalArgumentException(field + " must be a positive decimal id.");
        }
        try {
            Long.parseLong(normalized);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(field + " exceeds the supported ID range.");
        }
        return normalized;
    }

    private static boolean validPrice(BigDecimal value) {
        return value == null || (value.signum() >= 0 && value.stripTrailingZeros().scale() <= 2
                && value.compareTo(new BigDecimal("9999999999.99")) <= 0);
    }
}
