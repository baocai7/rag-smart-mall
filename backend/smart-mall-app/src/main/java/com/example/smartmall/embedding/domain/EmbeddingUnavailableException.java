package com.example.smartmall.embedding.domain;

/** A transient provider failure after the per-request retry budget has been exhausted. */
public class EmbeddingUnavailableException extends IllegalStateException {
    private static final long serialVersionUID = 1L;

    public EmbeddingUnavailableException() {
        super("Embedding provider is temporarily unavailable.");
    }
}
