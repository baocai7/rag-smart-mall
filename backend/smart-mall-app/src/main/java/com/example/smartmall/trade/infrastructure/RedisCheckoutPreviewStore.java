package com.example.smartmall.trade.infrastructure;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RedisCheckoutPreviewStore implements CheckoutPreviewStore {

    private static final Logger LOG = LoggerFactory.getLogger(RedisCheckoutPreviewStore.class);
    private static final String KEY_PREFIX = "smart-mall:checkout-preview:v1:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisCheckoutPreviewStore(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void save(String token, CheckoutPreviewSnapshot snapshot, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(
                    key(token), objectMapper.writeValueAsString(snapshot), ttl);
        } catch (Exception exception) {
            LOG.warn("checkout_preview_write_failed userId={} exceptionType={}",
                    Long.toUnsignedString(snapshot.userId()), exception.getClass().getSimpleName());
            throw unavailable();
        }
    }

    @Override
    public Optional<CheckoutPreviewSnapshot> find(String token) {
        try {
            String value = redisTemplate.opsForValue().get(key(token));
            if (value == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(value, CheckoutPreviewSnapshot.class));
        } catch (Exception exception) {
            LOG.warn("checkout_preview_read_failed exceptionType={}", exception.getClass().getSimpleName());
            throw unavailable();
        }
    }

    @Override
    public void delete(String token) {
        try {
            redisTemplate.delete(key(token));
        } catch (Exception exception) {
            LOG.warn("checkout_preview_delete_failed exceptionType={}", exception.getClass().getSimpleName());
            throw unavailable();
        }
    }

    private String key(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII));
            return KEY_PREFIX + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private ApiException unavailable() {
        return new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Checkout preview storage is temporarily unavailable.");
    }
}
