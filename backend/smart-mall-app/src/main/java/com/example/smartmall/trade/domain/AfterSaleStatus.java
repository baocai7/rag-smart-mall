package com.example.smartmall.trade.domain;

import java.util.Locale;

public enum AfterSaleStatus {
    SUBMITTED,
    REVIEWING,
    APPROVED,
    REJECTED,
    RETURNING,
    RECEIVED,
    REFUND_PLACEHOLDER,
    COMPLETED,
    CLOSED;

    public static AfterSaleStatus fromCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("After-sale status is required.");
        }
        try {
            return valueOf(code.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown after-sale status: " + code, ex);
        }
    }
}
