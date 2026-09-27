package com.example.smartmall.catalog.application;

public record AdminProductListCriteria(
        String q,
        String categoryId,
        String status,
        String page,
        String size) {
}
