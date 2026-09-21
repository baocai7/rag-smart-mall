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

    public static String loginAccount(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isPhone(String normalizedAccount) {
        return normalizedAccount.matches("^1\\d{10}$");
    }
}
