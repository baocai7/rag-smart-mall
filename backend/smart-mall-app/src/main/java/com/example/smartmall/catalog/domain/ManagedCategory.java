package com.example.smartmall.catalog.domain;

public record ManagedCategory(
        long id,
        Long parentId,
        String code,
        String name,
        int level,
        int sortOrder,
        boolean enabled,
        long productCount,
        int version) {
}
