package com.example.smartmall.catalog.application;

public record UpdateCategoryCommand(
        String name,
        boolean parentSpecified,
        String parentId,
        Integer sortOrder,
        Long expectedVersion,
        long actorUserId) {
}
