package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.DictionaryCache;
import com.example.smartmall.catalog.domain.DictionaryDefinition;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RedisDictionaryCache implements DictionaryCache {

    private static final Logger LOG = LoggerFactory.getLogger(RedisDictionaryCache.class);
    private static final String KEY_PREFIX = "smart-mall:catalog:dictionary:v1:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final DictionaryCacheProperties properties;

    public RedisDictionaryCache(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            DictionaryCacheProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public Optional<DictionaryDefinition> find(String typeCode) {
        String key = key(typeCode);
        try {
            String value = redisTemplate.opsForValue().get(key);
            if (value == null) {
                return Optional.empty();
            }
            DictionaryDefinition dictionary = objectMapper.readValue(value, DictionaryDefinition.class);
            if (!typeCode.equals(dictionary.typeCode())) {
                safeDelete(key);
                return Optional.empty();
            }
            return Optional.of(dictionary);
        } catch (Exception exception) {
            LOG.warn("dictionary_cache_read_failed typeCode={} exceptionType={}",
                    typeCode, exception.getClass().getSimpleName());
            safeDelete(key);
            return Optional.empty();
        }
    }

    @Override
    public void put(DictionaryDefinition dictionary) {
        try {
            redisTemplate.opsForValue().set(
                    key(dictionary.typeCode()),
                    objectMapper.writeValueAsString(dictionary),
                    properties.cacheTtl());
        } catch (Exception exception) {
            LOG.warn("dictionary_cache_write_failed typeCode={} exceptionType={}",
                    dictionary.typeCode(), exception.getClass().getSimpleName());
        }
    }

    @Override
    public void invalidate(String typeCode) {
        safeDelete(key(typeCode));
    }

    private void safeDelete(String key) {
        try {
            redisTemplate.delete(key);
        } catch (RuntimeException exception) {
            LOG.warn("dictionary_cache_cleanup_failed exceptionType={}", exception.getClass().getSimpleName());
        }
    }

    private String key(String typeCode) {
        return KEY_PREFIX + typeCode;
    }
}
