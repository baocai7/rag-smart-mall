package com.example.smartmall.search.domain;

import java.util.Locale;

/** Only server-owned sort policies; caller input never becomes an Elasticsearch field/expression. */
public enum ProductSearchSort {
    RELEVANCE, PRICE_ASC, PRICE_DESC;

    public static ProductSearchSort parse(String value) {
        String normalized = value == null || value.isBlank() ? "relevance" : value.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "relevance" -> RELEVANCE;
            case "price_asc" -> PRICE_ASC;
            case "price_desc" -> PRICE_DESC;
            default -> throw new IllegalArgumentException("sort must be relevance, price_asc, or price_desc.");
        };
    }
}
