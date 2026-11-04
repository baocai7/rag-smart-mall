package com.example.smartmall.catalog.application;

public record CreateCategoryAttributeCommand(
        long categoryId,
        long attributeId,
        boolean required,
        boolean sku,
        int sortOrder,
        long actorUserId) {
}
