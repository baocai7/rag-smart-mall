package com.example.smartmall.search.domain;

public record ProductIndexJobRetryState(
        String status,
        int retryCount,
        int maxRetry,
        String outboxStatus) {
}
