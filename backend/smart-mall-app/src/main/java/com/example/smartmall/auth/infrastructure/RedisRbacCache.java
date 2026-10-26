package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.AuthorizationSnapshot;
import com.example.smartmall.auth.domain.RbacCache;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RedisRbacCache implements RbacCache {

    private static final Logger LOG = LoggerFactory.getLogger(RedisRbacCache.class);
    private static final String KEY_PREFIX = "smart-mall:rbac:v1:user:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final RbacProperties properties;

    public RedisRbacCache(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            RbacProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public Optional<AuthorizationSnapshot> find(long userId) {
        String key = key(userId);
        try {
            String value = redisTemplate.opsForValue().get(key);
            if (value == null) {
                return Optional.empty();
            }
            AuthorizationSnapshot snapshot = objectMapper.readValue(value, AuthorizationSnapshot.class);
            if (snapshot.userId() != userId) {
                safeDelete(key);
                return Optional.empty();
            }
            return Optional.of(snapshot);
        } catch (Exception exception) {
            LOG.warn("rbac_cache_read_failed userId={} exceptionType={}",
                    Long.toUnsignedString(userId), exception.getClass().getSimpleName());
            safeDelete(key);
            return Optional.empty();
        }
    }

    @Override
    public void put(AuthorizationSnapshot snapshot) {
        try {
            redisTemplate.opsForValue().set(
                    key(snapshot.userId()),
                    objectMapper.writeValueAsString(snapshot),
                    properties.cacheTtl());
        } catch (Exception exception) {
            LOG.warn("rbac_cache_write_failed userId={} exceptionType={}",
                    Long.toUnsignedString(snapshot.userId()), exception.getClass().getSimpleName());
        }
    }

    @Override
    public void invalidate(long userId) {
        redisTemplate.delete(key(userId));
    }

    private void safeDelete(String key) {
        try {
            redisTemplate.delete(key);
        } catch (RuntimeException exception) {
            LOG.warn("rbac_cache_cleanup_failed exceptionType={}", exception.getClass().getSimpleName());
        }
    }

    private String key(long userId) {
        return KEY_PREFIX + Long.toUnsignedString(userId);
    }
}
