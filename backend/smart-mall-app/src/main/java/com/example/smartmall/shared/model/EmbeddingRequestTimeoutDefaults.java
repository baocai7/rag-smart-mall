package com.example.smartmall.shared.model;

import java.time.Duration;
import java.util.Objects;

public record EmbeddingRequestTimeoutDefaults(Duration requestTimeout) {
    public EmbeddingRequestTimeoutDefaults {
        Objects.requireNonNull(requestTimeout,"requestTimeout");
        if(requestTimeout.isZero() || requestTimeout.isNegative()) throw new IllegalArgumentException("Request timeout must be positive.");
    }
}
