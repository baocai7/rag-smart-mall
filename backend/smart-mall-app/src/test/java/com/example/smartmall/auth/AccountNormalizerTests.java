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

    @Test
    void loginAccountNormalizesUsernameAndDetectsPhone() {
        assertThat(AccountNormalizer.loginAccount(" Alice_01 ")).isEqualTo("alice_01");
        assertThat(AccountNormalizer.isPhone("13800138000")).isTrue();
        assertThat(AccountNormalizer.isPhone("alice_01")).isFalse();
    }
}
