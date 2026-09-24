package com.example.smartmall.catalog.domain;

public record CategoryRecord(
        long id,
        Long parentId,
        String code,
        String name,
        int level,
        String path,
        int sortOrder,
        String status,
        int version) {
}
