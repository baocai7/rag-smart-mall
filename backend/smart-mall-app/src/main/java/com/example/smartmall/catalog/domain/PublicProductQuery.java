package com.example.smartmall.catalog.domain;

import java.math.BigDecimal;

public record PublicProductQuery(
        Long categoryId,
        String brand,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        Sort sort,
        int page,
        int size) {

    public enum Sort {
        CATALOG,
        PRICE_ASC,
        PRICE_DESC
    }
}
