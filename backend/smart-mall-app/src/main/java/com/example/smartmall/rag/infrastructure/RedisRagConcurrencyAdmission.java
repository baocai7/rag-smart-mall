package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.application.RagConcurrencyProperties;
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagConcurrencyAdmission;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.error.RateLimitException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** Redis-backed atomic owner/model admission with expiring, explicitly releasable leases. */
@Component
public class RedisRagConcurrencyAdmission implements RagConcurrencyAdmission {

    private static final Logger log = LoggerFactory.getLogger(RedisRagConcurrencyAdmission.class);
    private static final String KEY_PREFIX = "smart-mall:rag:{admission}:";
    private static final String MODEL_KEY = KEY_PREFIX + "model";
    private static final long LEASE_GRACE_MILLIS = 30_000L;
    private static final DefaultRedisScript<String> ACQUIRE_SCRIPT = new DefaultRedisScript<>("""
            local time = redis.call('TIME')
            local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
            local leaseTtl = tonumber(ARGV[1])
            local expiresAt = now + leaseTtl
            local ownerLimit = tonumber(ARGV[2])
            local modelLimit = tonumber(ARGV[3])
            local token = ARGV[4]

            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now)
            redis.call('ZREMRANGEBYSCORE', KEYS[2], '-inf', now)

            local function retryAfter(key, limit)
              if redis.call('ZCARD', key) < limit then return 0 end
              local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
              if not oldest[2] then return 1 end
              return math.max(1, math.ceil((tonumber(oldest[2]) - now) / 1000))
            end

            local ownerRetry = retryAfter(KEYS[1], ownerLimit)
            if ownerRetry > 0 then return '0:' .. tostring(ownerRetry) end
            local modelRetry = retryAfter(KEYS[2], modelLimit)
            if modelRetry > 0 then return '0:' .. tostring(modelRetry) end

            redis.call('ZADD', KEYS[1], expiresAt, token)
            redis.call('ZADD', KEYS[2], expiresAt, token)
            redis.call('PEXPIRE', KEYS[1], leaseTtl)
            redis.call('PEXPIRE', KEYS[2], leaseTtl)
            return '1:0'
            """, String.class);
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>("""
            local ownerRemoved = redis.call('ZREM', KEYS[1], ARGV[1])
            local modelRemoved = redis.call('ZREM', KEYS[2], ARGV[1])
            if redis.call('ZCARD', KEYS[1]) == 0 then redis.call('DEL', KEYS[1]) end
            if redis.call('ZCARD', KEYS[2]) == 0 then redis.call('DEL', KEYS[2]) end
            return ownerRemoved + modelRemoved
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final RagConcurrencyProperties properties;
    private final long leaseTtlMillis;

    public RedisRagConcurrencyAdmission(StringRedisTemplate redisTemplate,
            RagConcurrencyProperties properties, RagStreamExecutionProperties streamProperties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.leaseTtlMillis = Math.addExact(streamProperties.timeout().toMillis(), LEASE_GRACE_MILLIS);
    }

    @Override
    public Permit acquire(ConversationOwner owner) {
        if (owner == null) {
            throw new IllegalArgumentException("A conversation owner is required.");
        }
        String ownerKey = KEY_PREFIX + "owner:" + fingerprint(owner);
        String token = UUID.randomUUID().toString();
        String decision;
        try {
            decision = redisTemplate.execute(ACQUIRE_SCRIPT, List.of(ownerKey, MODEL_KEY),
                    Long.toString(leaseTtlMillis), Integer.toString(owner.isGuest()
                            ? properties.maxGuestStreams() : properties.maxUserStreams()),
                    Integer.toString(properties.maxModelCalls()), token);
        } catch (DataAccessException exception) {
            throw unavailable();
        }
        if (decision == null) {
            throw unavailable();
        }
        if (decision.startsWith("0:")) {
            try {
                throw new RateLimitException(Long.parseLong(decision.substring(2)));
            } catch (NumberFormatException exception) {
                throw unavailable();
            }
        }
        if (!"1:0".equals(decision)) {
            throw unavailable();
        }
        return new RedisPermit(ownerKey, token);
    }

    private String fingerprint(ConversationOwner owner) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            if (owner.isGuest()) {
                digest.update((byte) 'g');
                digest.update(owner.guestKeyHash());
            } else {
                digest.update((byte) 'u');
                digest.update(ByteBuffer.allocate(Long.BYTES).putLong(owner.userId()).array());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "RAG admission control is temporarily unavailable.");
    }

    private final class RedisPermit implements Permit {
        private final String ownerKey;
        private final String token;
        private final AtomicBoolean closed = new AtomicBoolean();

        private RedisPermit(String ownerKey, String token) {
            this.ownerKey = ownerKey;
            this.token = token;
        }

        @Override
        public void close() {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            // Cancellation interrupts the generation worker. Lettuce refuses a synchronous
            // command on an already interrupted thread, so preserve the flag around cleanup.
            boolean interrupted = Thread.interrupted();
            try {
                redisTemplate.execute(RELEASE_SCRIPT, List.of(ownerKey, MODEL_KEY), token);
            } catch (DataAccessException exception) {
                // The bounded lease expires even when explicit release cannot reach Redis.
                log.warn("event=rag_admission_release_failed");
            } finally {
                if (interrupted) Thread.currentThread().interrupt();
            }
        }
    }
}
