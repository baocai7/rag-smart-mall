// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入字典缓存读取、回填及失效端口。
import com.example.smartmall.catalog.domain.DictionaryCache;
// 引入字典类型及条目数据。
import com.example.smartmall.catalog.domain.DictionaryDefinition;
// 引入JSON 编解码。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入显式表达可能不存在的结果。
import java.util.Optional;
// 引入缓存故障降级日志。
import org.slf4j.Logger;
// 引入缓存故障降级日志。
import org.slf4j.LoggerFactory;
// 引入字典缓存的 Redis 字符串读写。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入Spring 仓储组件注册注解。
import org.springframework.stereotype.Repository;

// 注册为 Spring 仓储组件，承接目录持久化访问。
@Repository
// 将字典序列化到 Redis 并设置有效期；读取、写入或清理失败时记录日志并降级，不让缓存故障阻断字典数据库读取。
public class RedisDictionaryCache implements DictionaryCache {

    // 记录缓存降级的异常类型，便于排查依赖故障。
    private static final Logger LOG = LoggerFactory.getLogger(RedisDictionaryCache.class);
    // 字典缓存键的命名空间与格式版本。
    private static final String KEY_PREFIX = "smart-mall:catalog:dictionary:v1:";

    // Redis 字符串读写客户端。
    private final StringRedisTemplate redisTemplate;
    // JSON 序列化与解析工具。
    private final ObjectMapper objectMapper;
    // 字典缓存配置。
    private final DictionaryCacheProperties properties;

    // 注入字典处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public RedisDictionaryCache(
            // Redis 字符串读写客户端。
            StringRedisTemplate redisTemplate,
            // JSON 序列化与解析工具。
            ObjectMapper objectMapper,
            // 字典缓存配置。
            DictionaryCacheProperties properties) {
        // 保存注入的Redis 字符串读写客户端。
        this.redisTemplate = redisTemplate;
        // 保存注入的JSON 序列化与解析工具。
        this.objectMapper = objectMapper;
        // 保存注入的字典缓存配置。
        this.properties = properties;
    }

    // 实现接口约定的目录操作。
    @Override
    // 按标识读取当前数据，未找到时返回 Optional.empty。
    public Optional<DictionaryDefinition> find(String typeCode) {
        // 设置字典缓存键：把字典类型编码拼接到版本化缓存命名空间。
        String key = key(typeCode);
        // 缓存属于可降级依赖，此处捕获失败以保留数据库读取能力。
        try {
            // 设置待处理的值：从 Redis 读取指定类型的字典 JSON。
            String value = redisTemplate.opsForValue().get(key);
            // 未提供可选值，按当前字段的空值规则处理。
            if (value == null) {
                // 返回未找到可用数据的空 Optional。
                return Optional.empty();
            }
            // 设置字典及条目：按目标类型反序列化已存储的 JSON。
            DictionaryDefinition dictionary = objectMapper.readValue(value, DictionaryDefinition.class);
            // 缓存内容的字典类型与键不一致，清理污染缓存并回退数据库。
            if (!typeCode.equals(dictionary.typeCode())) {
                safeDelete(key);
                // 返回未找到可用数据的空 Optional。
                return Optional.empty();
            }
            // 按标识读取当前数据，未找到时返回 Optional.empty。
            return Optional.of(dictionary);
        // 缓存操作失败时只记录异常类型，保持数据库回退路径可用。
        } catch (Exception exception) {
            // 记录缓存降级的操作和异常类型，便于定位 Redis 或 JSON 故障。
            LOG.warn("dictionary_cache_read_failed typeCode={} exceptionType={}",
                    typeCode, exception.getClass().getSimpleName());
            safeDelete(key);
            // 返回未找到可用数据的空 Optional。
            return Optional.empty();
        }
    }

    // 实现接口约定的目录操作。
    @Override
    // 按类型编码写入字典 JSON 缓存，并设置配置中的有效期；失败时仅记录日志。
    public void put(DictionaryDefinition dictionary) {
        // 缓存属于可降级依赖，此处捕获失败以保留数据库读取能力。
        try {
            // 把字典序列化后写入 Redis，并使用配置的 TTL。
            redisTemplate.opsForValue().set(
                    // 向当前命令、记录或响应传入字典类型编码。
                    key(dictionary.typeCode()),
                    objectMapper.writeValueAsString(dictionary),
                    // 传入字典缓存有效期字段。
                    properties.cacheTtl());
        // 缓存操作失败时只记录异常类型，保持数据库回退路径可用。
        } catch (Exception exception) {
            // 记录缓存降级的操作和异常类型，便于定位 Redis 或 JSON 故障。
            LOG.warn("dictionary_cache_write_failed typeCode={} exceptionType={}",
                    // 向当前命令、记录或响应传入字典类型编码。
                    dictionary.typeCode(), exception.getClass().getSimpleName());
        }
    }

    // 实现接口约定的目录操作。
    @Override
    // 清理指定字典类型的缓存键。
    public void invalidate(String typeCode) {
        safeDelete(key(typeCode));
    }

    // 尝试删除失效缓存键，Redis 清理失败只写日志。
    private void safeDelete(String key) {
        // 缓存属于可降级依赖，此处捕获失败以保留数据库读取能力。
        try {
            // 移除失效或内容不匹配的字典缓存键。
            redisTemplate.delete(key);
        // 缓存操作失败时只记录异常类型，保持数据库回退路径可用。
        } catch (RuntimeException exception) {
            // 记录缓存降级的操作和异常类型，便于定位 Redis 或 JSON 故障。
            LOG.warn("dictionary_cache_cleanup_failed exceptionType={}", exception.getClass().getSimpleName());
        }
    }

    // 把字典类型编码拼接到版本化缓存命名空间。
    private String key(String typeCode) {
        // 返回字典缓存命名空间与类型编码组成的完整键。
        return KEY_PREFIX + typeCode;
    }
}
