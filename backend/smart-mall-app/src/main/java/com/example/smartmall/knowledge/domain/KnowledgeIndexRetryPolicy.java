package com.example.smartmall.knowledge.domain;

import java.time.Duration;

public final class KnowledgeIndexRetryPolicy {

    private static final long BASE_DELAY_SECONDS = 30;
    private static final long MAX_DELAY_SECONDS = 15 * 60;

    private KnowledgeIndexRetryPolicy() {
    }

    public static boolean canRetry(String status, int retryCount, int maxRetry) {
        return "FAILED".equals(status) && retryCount >= 0 && maxRetry > 0 && retryCount < maxRetry;
    }

    public static Duration delayBeforeRetry(int retryCount) {
        if (retryCount < 0) {
            throw new IllegalArgumentException("retryCount must not be negative");
        }
        long multiplier = 1L << Math.min(retryCount, 5);
        return Duration.ofSeconds(Math.min(MAX_DELAY_SECONDS, BASE_DELAY_SECONDS * multiplier));
    }
}
