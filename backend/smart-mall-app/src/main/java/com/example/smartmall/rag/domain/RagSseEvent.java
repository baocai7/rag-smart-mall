package com.example.smartmall.rag.domain;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record RagSseEvent(
        String eventId,
        RagSseEventType type,
        long sequence,
        String traceId,
        Map<String, Object> data) {

    public RagSseEvent {
        eventId = Objects.requireNonNull(eventId, "eventId");
        type = Objects.requireNonNull(type, "type");
        traceId = Objects.requireNonNull(traceId, "traceId");
        data = data == null ? null : freezeMap(data);
    }

    private static Map<String, Object> freezeMap(Map<String, Object> value) {
        Map<String, Object> copy = new LinkedHashMap<>();
        for (var entry : value.entrySet()) {
            if (entry.getKey() == null) {
                throw new IllegalArgumentException("SSE data keys must be strings.");
            }
            copy.put(entry.getKey(), freeze(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }

    private static Object freeze(Object value) {
        if (value == null || value instanceof String || value instanceof Boolean || value instanceof Byte
                || value instanceof Short || value instanceof Integer || value instanceof Long
                || value instanceof Float || value instanceof Double || value instanceof BigInteger
                || value instanceof BigDecimal) {
            return value;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (var entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key)) {
                    throw new IllegalArgumentException("SSE data keys must be strings.");
                }
                copy.put(key, freeze(entry.getValue()));
            }
            return Collections.unmodifiableMap(copy);
        }
        if (value instanceof Iterable<?> iterable) {
            List<Object> copy = new ArrayList<>();
            for (Object item : iterable) {
                copy.add(freeze(item));
            }
            return Collections.unmodifiableList(copy);
        }
        throw new IllegalArgumentException("SSE data must contain only JSON-compatible values.");
    }
}
