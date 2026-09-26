package com.example.smartmall.catalog.domain;

public record ManagedCategoryAttribute(
        long attributeId,
        String code,
        String name,
        String valueType,
        String unit,
        String optionJson,
        boolean required,
        boolean sku,
        int sortOrder) {
}
