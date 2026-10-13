package com.example.smartmall.search.application;

public record PublicProductSearchCriteria(String q, String categoryId, String brand, String minPrice,
        String maxPrice, String onSaleOnly, String onlyInStock, String sort, String page, String size, String mode) { }
