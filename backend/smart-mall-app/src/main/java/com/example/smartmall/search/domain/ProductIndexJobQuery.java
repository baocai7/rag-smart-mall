package com.example.smartmall.search.domain;

public record ProductIndexJobQuery(
        Long productId,
        String jobType,
        String status,
        String stage,
        int page,
        int size) {
}
