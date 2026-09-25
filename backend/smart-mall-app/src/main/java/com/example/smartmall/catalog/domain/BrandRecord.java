package com.example.smartmall.catalog.domain;

public record BrandRecord(
        long id,
        String code,
        String name,
        String description,
        int sortOrder,
        String status,
        int version) {
}
