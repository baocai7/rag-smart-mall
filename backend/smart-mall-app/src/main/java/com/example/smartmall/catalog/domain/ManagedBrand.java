package com.example.smartmall.catalog.domain;

public record ManagedBrand(
        long id,
        String code,
        String name,
        Long logoFileId,
        String description,
        int sortOrder,
        boolean enabled,
        long productCount,
        int version) {
}
