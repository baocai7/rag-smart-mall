package com.example.smartmall.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.auth.domain.ProtectedMobile;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class AesGcmMobileProtectorTests {

    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Test
    void encryptionUsesRandomNonceWhileLookupHashRemainsStable() {
        AesGcmMobileProtector protector = new AesGcmMobileProtector(
                ENCRYPTION_KEY, new HmacSha256ValueHasher(HMAC_KEY), new SecureRandom());

        ProtectedMobile first = protector.protect("13800138000");
        ProtectedMobile second = protector.protect("13800138000");

        assertThat(first.cipherText()).isNotEqualTo(second.cipherText());
        assertThat(first.lookupHash()).containsExactly(second.lookupHash());
        assertThat(first.lookupHash()).hasSize(32);
        assertThat(new String(first.cipherText(), StandardCharsets.UTF_8))
                .doesNotContain("13800138000");
        assertThat(protector.reveal(first.cipherText())).isEqualTo("13800138000");
    }

    @Test
    void revealRejectsTamperedCiphertext() {
        AesGcmMobileProtector protector = new AesGcmMobileProtector(
                ENCRYPTION_KEY, new HmacSha256ValueHasher(HMAC_KEY), new SecureRandom());
        byte[] tampered = protector.protect("13800138000").cipherText();
        tampered[tampered.length - 1] ^= 1;

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> protector.reveal(tampered))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Unable to reveal mobile data");
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
