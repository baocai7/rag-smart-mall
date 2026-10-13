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
        if (!validId(productId) || title == null || title.isBlank()
                || !"ON_SALE".equals(status) || !validId(categoryId)
                || !validPrice(priceMin) || !validPrice(priceMax)
                || priceMin.compareTo(priceMax) > 0 || version < 0 || !Double.isFinite(score)) {
            throw new IllegalArgumentException("Product search hit is invalid.");
        }
    }

    private static boolean validId(String value) {
        if (value == null || !value.matches("[1-9][0-9]{0,18}")) { return false; }
        try {
            return Long.parseLong(value) > 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private static boolean validPrice(BigDecimal value) {
        return value != null && value.signum() >= 0 && value.stripTrailingZeros().scale() <= 2
                && value.compareTo(new BigDecimal("9999999999.99")) <= 0;
    }
}
