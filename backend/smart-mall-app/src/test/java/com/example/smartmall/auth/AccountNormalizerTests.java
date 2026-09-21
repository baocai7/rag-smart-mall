package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.auth.domain.AccountNormalizer;
import org.junit.jupiter.api.Test;

class AccountNormalizerTests {

    @Test
    void usernameIsTrimmedAndFoldedToLowercase() {
        assertThat(AccountNormalizer.username("  Alice_01  ")).isEqualTo("alice_01");
    }

    @Test
    void phoneIsTrimmedWithoutChangingDigits() {
        assertThat(AccountNormalizer.phone(" 13800138000 ")).isEqualTo("13800138000");
    }
}
