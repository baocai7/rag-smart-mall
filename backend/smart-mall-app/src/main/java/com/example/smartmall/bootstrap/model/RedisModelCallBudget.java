package com.example.smartmall.bootstrap.model;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.error.RateLimitException;
import com.example.smartmall.shared.model.ModelCallBudget;
import java.util.List;
import java.util.Objects;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** Shared by all app instances. UTC days and expiry use Redis TIME to avoid JVM clock skew. */
@Component
public class RedisModelCallBudget implements ModelCallBudget {
    private static final String PREFIX = "smart-mall:model:{daily-budget}:";
    private static final DefaultRedisScript<Long> CONSUME = new DefaultRedisScript<>("""
            local now = tonumber(redis.call('TIME')[1])
            local day = math.floor(now / 86400)
            local nextDay = (day + 1) * 86400
            local storedDay = redis.call('HGET', KEYS[1], 'day')
            local used = 0
            if storedDay then
              local stored = tonumber(storedDay)
              if not stored or stored < 0 or stored ~= math.floor(stored) or stored > day then return -1 end
              if stored == day then
                used = tonumber(redis.call('HGET', KEYS[1], 'used'))
                if not used or used < 0 or used ~= math.floor(used) then return -1 end
              end
            end
            if used >= tonumber(ARGV[1]) then return math.max(1, nextDay - now) end
            redis.call('HSET', KEYS[1], 'day', day, 'used', used + 1)
            redis.call('EXPIREAT', KEYS[1], nextDay + 86400)
            return 0
            """, Long.class);
    private final StringRedisTemplate redis;
    private final ModelCallBudgetProperties properties;

    public RedisModelCallBudget(StringRedisTemplate redis, ModelCallBudgetProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    @Override
    public void consume(Kind kind) {
        Objects.requireNonNull(kind, "kind");
        Long retryAfter;
        try {
            retryAfter = redis.execute(CONSUME, List.of(PREFIX + kind.name()),
                    Integer.toString(kind == Kind.CHAT ? properties.chatCalls() : properties.embeddingCalls()));
        } catch (DataAccessException exception) {
            throw unavailable();
        }
        if (retryAfter == null || retryAfter < 0 || retryAfter > 86400) throw unavailable();
        if (retryAfter > 0) throw new RateLimitException(retryAfter);
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Model call budget control is temporarily unavailable.");
    }
}
