package com.example.smartmall.search.domain;

import java.math.BigDecimal;
import java.util.List;

/** A fixed top-100 fusion window, independent of the requested page. */
public record HybridProductSearchQuery(String text, String categoryId, String brandId,
        BigDecimal minPrice, BigDecimal maxPrice, boolean onlyInStock, int page, int pageSize,
        ProductSearchSort sort, String brandName) {
    public HybridProductSearchQuery {
        sort = sort == null ? ProductSearchSort.RELEVANCE : sort;
        var validated = new ProductSearchQuery(text, categoryId, brandId, minPrice, maxPrice,
                onlyInStock, page, pageSize, List.of(), ProductSearchSort.RELEVANCE, brandName);
        text = validated.text();
        categoryId = validated.categoryId();
        brandId = validated.brandId();
        brandName = validated.brandName();
        if ((long) page * pageSize > ProductSearchQuery.VECTOR_CANDIDATE_WINDOW) {
            throw new IllegalArgumentException("Hybrid search is limited to its first 100 candidates.");
        }
    }

    public HybridProductSearchQuery(String text, String categoryId, String brandId, BigDecimal minPrice,
            BigDecimal maxPrice, boolean onlyInStock, int page, int pageSize) {
        this(text, categoryId, brandId, minPrice, maxPrice, onlyInStock, page, pageSize,
                ProductSearchSort.RELEVANCE, null);
    }

    public HybridProductSearchQuery(String text, String categoryId, String brandId, BigDecimal minPrice,
            BigDecimal maxPrice, boolean onlyInStock, int page, int pageSize, ProductSearchSort sort) {
        this(text, categoryId, brandId, minPrice, maxPrice, onlyInStock, page, pageSize, sort, null);
    }

    public ProductSearchQuery keywordCandidates() {
        return new ProductSearchQuery(text, categoryId, brandId, minPrice, maxPrice, onlyInStock,
                1, ProductSearchQuery.VECTOR_CANDIDATE_WINDOW, List.of(), ProductSearchSort.RELEVANCE, brandName);
    }

    public ProductSearchQuery vectorCandidates(List<Double> vector) {
        return new ProductSearchQuery("", categoryId, brandId, minPrice, maxPrice, onlyInStock,
                1, ProductSearchQuery.VECTOR_CANDIDATE_WINDOW, vector, ProductSearchSort.RELEVANCE, brandName);
    }
}
