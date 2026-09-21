package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.SensitiveValueHasher;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class HmacSha256ValueHasher implements SensitiveValueHasher {

    private final byte[] key;

    public HmacSha256ValueHasher(String keyBase64) {
        this.key = decodeKey(keyBase64);
    }

    @Override
    public byte[] hash(String normalizedValue) {
        try {
            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(key, "HmacSHA256"));
            return hmac.doFinal(normalizedValue.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to hash sensitive value", exception);
        }
    }

    private byte[] decodeKey(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            throw new IllegalStateException("PII_HMAC_KEY must be configured");
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(encoded.trim());
            if (decoded.length < 32) {
                throw new IllegalStateException("PII_HMAC_KEY must decode to at least 32 bytes");
            }
            return decoded;
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("PII_HMAC_KEY must be valid Base64", exception);
        }
    }
}
