package com.example.smartmall.embedding.domain;

/** Stable quota signal; provider response bodies and credentials are never retained. */
public final class EmbeddingQuotaExhaustedException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    public EmbeddingQuotaExhaustedException() {
        super("MODEL_QUOTA_EXHAUSTED: Embedding provider quota is unavailable.");
    }

    public String errorCode() {
        return "MODEL_QUOTA_EXHAUSTED";
    }
}
