package com.example.smartmall.catalog.application;

public record CreateCategoryCommand(
        String code,
        String name,
        String parentId,
        Integer sortOrder,
        long actorUserId) {
}
