package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.LoginPolicy;
import com.example.smartmall.auth.domain.LoginRateLimiter;
import com.example.smartmall.auth.domain.SensitiveValueHasher;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.error.RateLimitException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class RedisLoginRateLimiter implements LoginRateLimiter {

    private static final String KEY_PREFIX = "smart-mall:rate:login:";
    private static final DefaultRedisScript<Long> INCREMENT_SCRIPT = new DefaultRedisScript<>("""
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            local ttl = redis.call('PTTL', KEYS[1])
            if current > tonumber(ARGV[2]) then
              return ttl
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final SensitiveValueHasher hasher;
    private final LoginPolicy policy;

    public RedisLoginRateLimiter(
            StringRedisTemplate redisTemplate,
            SensitiveValueHasher hasher,
            LoginPolicy policy) {
        this.redisTemplate = redisTemplate;
        this.hasher = hasher;
        this.policy = policy;
    }

    @Override
    public void checkAllowed(String clientAddress, String normalizedAccount) {
        try {
            check(KEY_PREFIX + "ip:" + digest("login-ip", clientAddress),
                    policy.ipMaxAttempts(), policy.rateWindow());
            check(KEY_PREFIX + "account:" + digest("login-account", normalizedAccount),
                    policy.accountMaxAttempts(), policy.rateWindow());
        } catch (RateLimitException exception) {
            throw exception;
        } catch (DataAccessException exception) {
            throw new ApiException(
                    ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Authentication service is temporarily unavailable.");
        }
    }

    private void check(String key, int maximumAttempts, Duration window) {
        Long retryAfterMillis = redisTemplate.execute(
                INCREMENT_SCRIPT,
                List.of(key),
                Long.toString(window.toMillis()),
                Integer.toString(maximumAttempts));
        if (retryAfterMillis == null) {
            throw new ApiException(
                    ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Authentication service is temporarily unavailable.");
        }
        if (retryAfterMillis > 0) {
            throw new RateLimitException(Math.max(1, (retryAfterMillis + 999) / 1000));
        }
    }

    private String digest(String purpose, String value) {
        return HexFormat.of().formatHex(hasher.hash(purpose + ":" + value));
    }
}
