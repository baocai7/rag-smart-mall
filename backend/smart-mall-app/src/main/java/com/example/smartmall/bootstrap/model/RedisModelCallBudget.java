package com.example.smartmall.bootstrap.model;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.error.RateLimitException;
import com.example.smartmall.shared.model.ModelCallBudget;
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import com.example.smartmall.shared.model.ModelCallBudgetLimits;
import com.example.smartmall.shared.model.ModelCallBudgetLimitsProvider;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** Shared by all app instances. UTC days and expiry use Redis TIME to avoid JVM clock skew. */
@Component
public class RedisModelCallBudget implements ModelCallBudget, com.example.smartmall.shared.model.ModelCallBudgetStatusPort {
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
    private static final DefaultRedisScript<String> SNAPSHOT = new DefaultRedisScript<>("""
            local now = tonumber(redis.call('TIME')[1])
            local day = math.floor(now / 86400)
            local storedDay = redis.call('HGET', KEYS[1], 'day')
            local used = 0
            if storedDay then
              local stored = tonumber(storedDay)
              if not stored or stored < 0 or stored ~= math.floor(stored) or stored > day then return false end
              if stored == day then
                used = tonumber(redis.call('HGET', KEYS[1], 'used'))
                if not used or used < 0 or used ~= math.floor(used) then return false end
              end
            end
            return tostring(now) .. ':' .. tostring(day) .. ':' .. tostring(used)
            """, String.class);
    private final StringRedisTemplate redis;
    private final ModelCallBudgetLimitsProvider limits;

    public RedisModelCallBudget(StringRedisTemplate redis, ModelCallBudgetProperties properties) {
        this(redis, () -> new ModelCallBudgetLimits(properties.chatCalls(), properties.embeddingCalls()));
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RedisModelCallBudget(StringRedisTemplate redis, ModelCallBudgetLimitsProvider limits) {
        this.redis = redis;
        this.limits = limits;
    }

    @Override
    public void consume(Kind kind) {
        Objects.requireNonNull(kind, "kind");
        ModelCallBudgetLimits current = limits.current();
        Long retryAfter;
        try {
            retryAfter = redis.execute(CONSUME, List.of(PREFIX + kind.name()),
                    Integer.toString(kind == Kind.CHAT ? current.chatCalls() : current.embeddingCalls()));
        } catch (DataAccessException exception) {
            throw unavailable();
        }
        if (retryAfter == null || retryAfter < 0 || retryAfter > 86400) throw unavailable();
        if (retryAfter > 0) throw new RateLimitException(retryAfter);
    }

    public ModelCallBudgetSnapshot snapshot() {
        ModelCallBudgetLimits current = limits.current();
        try {
            long[] chat = readCounter(PREFIX + Kind.CHAT.name());
            long[] embedding = readCounter(PREFIX + Kind.EMBEDDING.name());
            if (chat[1] != embedding[1]) throw new IllegalStateException("Budget day changed during snapshot.");
            return new ModelCallBudgetSnapshot(current.chatCalls(), Math.toIntExact(chat[2]),
                    current.embeddingCalls(), Math.toIntExact(embedding[2]),
                    Instant.ofEpochSecond(Math.multiplyExact(chat[1] + 1, 86400)));
        } catch (DataAccessException | ArithmeticException | IllegalStateException exception) {
            throw unavailable();
        }
    }

    private long[] readCounter(String key) {
        String value = redis.execute(SNAPSHOT, List.of(key));
        if (value == null) throw new IllegalStateException("Budget counter is unavailable.");
        String[] fields = value.split(":", -1);
        if (fields.length != 3) throw new IllegalStateException("Budget counter is malformed.");
        long now = Long.parseLong(fields[0]);
        long day = Long.parseLong(fields[1]);
        long used = Long.parseLong(fields[2]);
        if (now < 0 || day < 0 || used < 0 || used > Integer.MAX_VALUE
                || day != now / 86400) throw new IllegalStateException("Budget counter is invalid.");
        return new long[] {now, day, used};
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Model call budget control is temporarily unavailable.");
    }
}
