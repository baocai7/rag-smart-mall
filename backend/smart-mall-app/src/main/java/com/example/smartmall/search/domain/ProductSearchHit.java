package com.example.smartmall.search.domain;

import java.math.BigDecimal;

/** Search projection fields; price and stock are hints, never checkout facts. */
public record ProductSearchHit(
        String productId,
        String title,
        String brandName,
        String categoryId,
        BigDecimal priceMin,
        BigDecimal priceMax,
        boolean stockAvailable,
        String status,
        long version,
        double score) {
    public ProductSearchHit {
        if (productId == null || !productId.matches("[1-9][0-9]*") || title == null || title.isBlank()
                || !"ON_SALE".equals(status) || categoryId == null || !categoryId.matches("[1-9][0-9]*")
                || priceMin == null || priceMax == null || priceMin.signum() < 0
                || priceMin.compareTo(priceMax) > 0 || version < 0 || !Double.isFinite(score)) {
            throw new IllegalArgumentException("Product search hit is invalid.");
        }
    }
}
