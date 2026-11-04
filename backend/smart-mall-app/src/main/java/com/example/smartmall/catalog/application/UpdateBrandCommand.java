package com.example.smartmall.catalog.application;

public record UpdateBrandCommand(
        String name,
        boolean descriptionSpecified,
        String description,
        Integer sortOrder,
        Long expectedVersion,
        long actorUserId) {
}
