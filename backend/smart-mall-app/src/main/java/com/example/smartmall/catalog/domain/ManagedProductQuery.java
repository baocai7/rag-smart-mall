package com.example.smartmall.catalog.domain;

public record ManagedProductQuery(
        String keyword,
        Long categoryId,
        Status status,
        int page,
        int size) {

    public enum Status {
        DRAFT,
        PENDING_REVIEW,
        ON_SALE,
        OFF_SALE
    }
}
