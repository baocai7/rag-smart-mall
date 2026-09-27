package com.example.smartmall.catalog.application;

public record PublicProductListCriteria(
        String q,
        String categoryId,
        String brand,
        String minPrice,
        String maxPrice,
        String onSaleOnly,
        String sort,
        String page,
        String size) {
}
