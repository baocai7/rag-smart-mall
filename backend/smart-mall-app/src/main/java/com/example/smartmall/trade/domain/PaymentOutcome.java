package com.example.smartmall.trade.domain;

import java.util.Locale;

public enum PaymentOutcome {
    SUCCESS,
    FAILED,
    CANCELLED;

    public static PaymentOutcome fromCode(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Payment result is required.");
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported payment result: " + value, exception);
        }
    }
}
