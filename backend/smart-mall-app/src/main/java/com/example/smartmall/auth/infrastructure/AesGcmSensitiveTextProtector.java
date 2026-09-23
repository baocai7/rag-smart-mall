package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.SensitiveTextProtector;
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class AesGcmSensitiveTextProtector implements SensitiveTextProtector {

    private static final byte KEY_VERSION = 1;
    private static final int NONCE_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final String AAD_PREFIX = "smart-mall:";
    private static final String AAD_SUFFIX = ":v1";

    private final byte[] encryptionKey;
    private final SecureRandom secureRandom;

    public AesGcmSensitiveTextProtector(String encryptionKeyBase64, SecureRandom secureRandom) {
        this.encryptionKey = decodeKey(encryptionKeyBase64);
        this.secureRandom = secureRandom;
    }

    @Override
    public byte[] protect(SensitiveTextPurpose purpose, String plaintext) {
        byte[] nonce = new byte[NONCE_LENGTH];
        secureRandom.nextBytes(nonce);
        try {
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, purpose, nonce);
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(1 + nonce.length + encrypted.length)
                    .put(KEY_VERSION)
                    .put(nonce)
                    .put(encrypted)
                    .array();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to protect sensitive text", exception);
        }
    }

    @Override
    public String reveal(SensitiveTextPurpose purpose, byte[] protectedValue) {
        if (protectedValue == null || protectedValue.length <= 1 + NONCE_LENGTH + 16) {
            throw new IllegalStateException("Protected sensitive text is malformed");
        }
        ByteBuffer payload = ByteBuffer.wrap(protectedValue);
        byte version = payload.get();
        if (version != KEY_VERSION) {
            throw new IllegalStateException("Protected sensitive text uses an unsupported key version");
        }
        byte[] nonce = new byte[NONCE_LENGTH];
        payload.get(nonce);
        byte[] ciphertext = new byte[payload.remaining()];
        payload.get(ciphertext);
        try {
            Cipher cipher = cipher(Cipher.DECRYPT_MODE, purpose, nonce);
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (AEADBadTagException exception) {
            throw new IllegalStateException("Protected sensitive text failed authentication", exception);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to reveal sensitive text", exception);
        }
    }

    private Cipher cipher(int mode, SensitiveTextPurpose purpose, byte[] nonce)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(
                mode,
                new SecretKeySpec(encryptionKey, "AES"),
                new GCMParameterSpec(GCM_TAG_BITS, nonce));
        cipher.updateAAD((AAD_PREFIX + purpose.associatedData() + AAD_SUFFIX)
                .getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    private byte[] decodeKey(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            throw new IllegalStateException("PII_ENCRYPTION_KEY must be configured");
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(encoded.trim());
            if (decoded.length != 32) {
                throw new IllegalStateException("PII_ENCRYPTION_KEY must decode to exactly 32 bytes");
            }
            return decoded;
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("PII_ENCRYPTION_KEY must be valid Base64", exception);
        }
    }
}
