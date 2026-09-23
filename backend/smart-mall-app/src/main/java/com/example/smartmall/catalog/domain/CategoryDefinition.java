package com.example.smartmall.catalog.domain;

public record CategoryDefinition(
        long id,
        Long parentId,
        String code,
        String name,
        int level,
        int sortOrder) {
}
