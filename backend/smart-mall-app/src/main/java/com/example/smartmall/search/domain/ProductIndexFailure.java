package com.example.smartmall.search.domain;

/** Only these constant errors are persisted; exception messages may contain sensitive content. */
public enum ProductIndexFailure {
    EMBEDDING_UNAVAILABLE(true),
    INDEX_UNAVAILABLE(true),
    MODEL_QUOTA_EXHAUSTED(false),
    MODEL_DAILY_CALL_LIMIT(false),
    WORKER_TIMEOUT(true),
    EMBEDDING_DIMENSION_MISMATCH(false),
    INVALID_PRODUCT_DOCUMENT(false),
    LEASE_EXPIRED(true);

    private final boolean retryable;

    ProductIndexFailure(boolean retryable) {
        this.retryable = retryable;
    }

    public boolean retryable() {
        return retryable;
    }
}
