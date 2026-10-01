package com.example.smartmall.trade.domain;

import java.util.Locale;

public enum OrderStatus {
    PENDING_PAYMENT,
    PAID,
    PICKING,
    SHIPPED,
    COMPLETED,
    CANCELLED,
    AFTER_SALE;

    public static OrderStatus fromCode(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Order status is required.");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if ("ALL".equals(normalized)) {
            return null;
        }
        try {
            return valueOf(normalized);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unknown order status: " + value, exception);
        }
    }
}
