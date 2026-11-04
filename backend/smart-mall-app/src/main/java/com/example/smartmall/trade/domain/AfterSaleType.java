package com.example.smartmall.trade.domain;

import java.util.Locale;

public enum AfterSaleType {
    RETURN_REFUND,
    REFUND_ONLY;

    public static AfterSaleType fromCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("After-sale type is required.");
        }
        try {
            return valueOf(code.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown after-sale type: " + code, ex);
        }
    }
}
