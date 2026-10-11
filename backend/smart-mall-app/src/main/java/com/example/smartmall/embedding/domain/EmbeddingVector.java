package com.example.smartmall.embedding.domain;

import java.util.List;

public record EmbeddingVector(int index, List<Double> values) {

    public EmbeddingVector {
        if (index < 0) {
            throw new IllegalArgumentException("index must not be negative");
        }
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("values must not be empty");
        }
        values = List.copyOf(values);
        if (values.stream().anyMatch(value -> value == null || !Double.isFinite(value))) {
            throw new IllegalArgumentException("embedding values must be finite numbers");
        }
    }
}
