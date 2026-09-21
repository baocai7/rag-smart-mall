package com.example.smartmall.auth.domain;

import java.util.Locale;

public final class AccountNormalizer {

    private AccountNormalizer() {
    }

    public static String username(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    public static String phone(String value) {
        return value.trim();
    }
}
