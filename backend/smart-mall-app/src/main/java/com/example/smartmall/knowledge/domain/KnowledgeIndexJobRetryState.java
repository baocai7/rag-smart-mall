package com.example.smartmall.knowledge.domain;

public record KnowledgeIndexJobRetryState(
        String status,
        int retryCount,
        int maxRetry) {
}
