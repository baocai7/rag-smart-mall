package com.example.smartmall.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.auth.domain.SensitiveTextPurpose;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class AesGcmSensitiveTextProtectorTests {

    private static final String KEY = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    private final AesGcmSensitiveTextProtector protector =
            new AesGcmSensitiveTextProtector(KEY, new SecureRandom());

    @Test
    void roundTripsUnicodeAndUsesRandomNonces() {
        String plaintext = "测试地址一号";

        byte[] first = protector.protect(SensitiveTextPurpose.ADDRESS_DETAIL, plaintext);
        byte[] second = protector.protect(SensitiveTextPurpose.ADDRESS_DETAIL, plaintext);

        assertThat(first).isNotEqualTo(second);
        assertThat(protector.reveal(SensitiveTextPurpose.ADDRESS_DETAIL, first))
                .isEqualTo(plaintext);
        assertThat(new String(first, StandardCharsets.UTF_8)).doesNotContain(plaintext);
    }

    @Test
    void rejectsPurposeSubstitutionAndCiphertextTampering() {
        byte[] protectedValue = protector.protect(
                SensitiveTextPurpose.ADDRESS_PHONE, "13800138000");

        assertThatThrownBy(() -> protector.reveal(
                SensitiveTextPurpose.ADDRESS_RECEIVER, protectedValue))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Protected sensitive text failed authentication");

        protectedValue[protectedValue.length - 1] ^= 1;
        assertThatThrownBy(() -> protector.reveal(
                SensitiveTextPurpose.ADDRESS_PHONE, protectedValue))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Protected sensitive text failed authentication");
    }
}
