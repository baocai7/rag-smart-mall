package com.example.smartmall.catalog.application;

public record CreateBrandCommand(
        String code,
        String name,
        String description,
        Integer sortOrder,
        long actorUserId) {
}
