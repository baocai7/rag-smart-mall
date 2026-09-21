package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.MobileProtector;
import com.example.smartmall.auth.domain.ProtectedMobile;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class AesGcmMobileProtector implements MobileProtector {

    private static final byte KEY_VERSION = 1;
    private static final int NONCE_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final byte[] ASSOCIATED_DATA = "sys_user.mobile:v1".getBytes(StandardCharsets.UTF_8);

    private final byte[] encryptionKey;
    private final byte[] hmacKey;
    private final SecureRandom secureRandom;

    public AesGcmMobileProtector(
            String encryptionKeyBase64,
            String hmacKeyBase64,
            SecureRandom secureRandom) {
        this.encryptionKey = decodeKey(encryptionKeyBase64, "PII_ENCRYPTION_KEY", 32, true);
        this.hmacKey = decodeKey(hmacKeyBase64, "PII_HMAC_KEY", 32, false);
        this.secureRandom = secureRandom;
    }

    @Override
    public ProtectedMobile protect(String normalizedPhone) {
        byte[] plaintext = normalizedPhone.getBytes(StandardCharsets.UTF_8);
        byte[] nonce = new byte[NONCE_LENGTH];
        secureRandom.nextBytes(nonce);

        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(encryptionKey, "AES"),
                    new GCMParameterSpec(GCM_TAG_BITS, nonce));
            cipher.updateAAD(ASSOCIATED_DATA);
            byte[] encrypted = cipher.doFinal(plaintext);

            ByteBuffer payload = ByteBuffer.allocate(1 + nonce.length + encrypted.length);
            payload.put(KEY_VERSION).put(nonce).put(encrypted);

            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            return new ProtectedMobile(payload.array(), hmac.doFinal(plaintext));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to protect mobile data", exception);
        }
    }

    private byte[] decodeKey(String encoded, String property, int minimumLength, boolean exactLength) {
        if (encoded == null || encoded.isBlank()) {
            throw new IllegalStateException(property + " must be configured");
        }
        try {
            byte[] key = Base64.getDecoder().decode(encoded.trim());
            boolean invalid = exactLength ? key.length != minimumLength : key.length < minimumLength;
            if (invalid) {
                String rule = exactLength ? "exactly " : "at least ";
                throw new IllegalStateException(property + " must decode to " + rule + minimumLength + " bytes");
            }
            return key;
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(property + " must be valid Base64", exception);
        }
    }
}
