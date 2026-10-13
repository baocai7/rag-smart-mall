package com.example.smartmall.search.infrastructure;

import com.example.smartmall.auth.application.ClientAddressFingerprintService;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.example.smartmall.search.domain.PublicSearchRateLimiter;
import com.example.smartmall.shared.error.RateLimitException;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** Redis-backed fixed-window limiter; the raw client address never becomes a Redis key. */
@Component
public class RedisPublicSearchRateLimiter implements PublicSearchRateLimiter {
    private static final String KEY_PREFIX = "smart-mall:rate:public-search:";
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>("""
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl < 0 then
              redis.call('SET', KEYS[1], 1, 'PX', ARGV[1])
              return 0
            end
            local current = tonumber(redis.call('GET', KEYS[1]))
            if not current or current < 1 then
              return -1
            end
            if current >= tonumber(ARGV[2]) then
              return math.max(1, ttl)
            end
            redis.call('INCR', KEYS[1])
            return 0
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final PublicProductSearchProperties properties;
    private final ClientAddressFingerprintService fingerprints;

    public RedisPublicSearchRateLimiter(StringRedisTemplate redisTemplate,
            PublicProductSearchProperties properties, ClientAddressFingerprintService fingerprints) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.fingerprints = fingerprints;
    }

    @Override
    public void checkAllowed(String clientAddress) {
        if (clientAddress == null || clientAddress.isBlank()) {
            throw new ProductSearchUnavailableException();
        }
        try {
            Long retryAfterMillis = redisTemplate.execute(SCRIPT,
                    List.of(KEY_PREFIX + fingerprints.forPublicSearch(clientAddress)),
                    Long.toString(properties.rateWindow().toMillis()),
                    Integer.toString(properties.rateMaxRequests()));
            if (retryAfterMillis == null || retryAfterMillis < 0) {
                throw unavailable();
            }
            if (retryAfterMillis > 0) {
                throw new RateLimitException(Math.max(1, (retryAfterMillis + 999) / 1000));
            }
        } catch (RateLimitException exception) {
            throw exception;
        } catch (DataAccessException exception) {
            throw unavailable();
        }
    }

    private ProductSearchUnavailableException unavailable() {
        return new ProductSearchUnavailableException();
    }
}
