package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.domain.ManagedBrand;

public record AdminBrandResponse(
        String id,
        String code,
        String name,
        String logoFileId,
        String description,
        int sort,
        boolean enabled,
        long productCount,
        int version) {

    public static AdminBrandResponse from(ManagedBrand brand) {
        return new AdminBrandResponse(
                Long.toUnsignedString(brand.id()),
                brand.code(),
                brand.name(),
                brand.logoFileId() == null ? null : Long.toUnsignedString(brand.logoFileId()),
                brand.description(),
                brand.sortOrder(),
                brand.enabled(),
                brand.productCount(),
                brand.version());
    }
}
