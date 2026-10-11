package com.example.smartmall.embedding.domain;

import java.util.Objects;

public record EmbeddingModelContract(String provider, String modelName, int dimensions) {

    public EmbeddingModelContract {
        if (provider == null || provider.isBlank()) {
            throw new IllegalArgumentException("provider must not be blank");
        }
        if (modelName == null || modelName.isBlank()) {
            throw new IllegalArgumentException("modelName must not be blank");
        }
        if (dimensions < 1) {
            throw new IllegalArgumentException("dimensions must be positive");
        }
        provider = provider.trim();
        modelName = modelName.trim();
    }

    public void requireSame(EmbeddingModelContract actual) {
        Objects.requireNonNull(actual, "actual contract must not be null");
        if (dimensions != actual.dimensions) {
            throw new EmbeddingDimensionMismatchException(
                    "Embedding dimension does not match the locked model contract.");
        }
    }
}
