package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.domain.ManagedCategory;

public record AdminCategoryResponse(
        String id,
        String parentId,
        String code,
        String name,
        int level,
        int sort,
        boolean enabled,
        long productCount,
        int version) {

    public static AdminCategoryResponse from(ManagedCategory category) {
        return new AdminCategoryResponse(
                Long.toUnsignedString(category.id()),
                category.parentId() == null ? null : Long.toUnsignedString(category.parentId()),
                category.code(),
                category.name(),
                category.level(),
                category.sortOrder(),
                category.enabled(),
                category.productCount(),
                category.version());
    }
}
