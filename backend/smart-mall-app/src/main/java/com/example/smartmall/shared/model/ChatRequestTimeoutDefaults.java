package com.example.smartmall.shared.model;

import java.time.Duration;
import java.util.Objects;

public record ChatRequestTimeoutDefaults(Duration requestTimeout) {
    public ChatRequestTimeoutDefaults {
        Objects.requireNonNull(requestTimeout,"requestTimeout");
        if(requestTimeout.isZero() || requestTimeout.isNegative()) throw new IllegalArgumentException("Request timeout must be positive.");
    }
}
