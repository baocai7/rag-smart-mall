package com.example.smartmall.shared.api;

import java.util.Objects;

public record SseEvent<T>(
        String id,
        String type,
        long sequence,
        String traceId,
        T data) {

    public SseEvent {
        requireText(id, "id");
        requireText(type, "type");
        requireText(traceId, "traceId");
        if (sequence < 0) {
            throw new IllegalArgumentException("sequence must be non-negative");
        }
        Objects.requireNonNull(data, "data must not be null");
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
