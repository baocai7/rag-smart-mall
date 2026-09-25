package com.example.smartmall.catalog.domain;

public record ManagedAttribute(
        long id,
        String code,
        String name,
        String valueType,
        String unit,
        String optionJson,
        boolean enabled) {
}
