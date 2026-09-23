package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class DictionaryIT {

    private static final long TYPE_ID = 9_400_001L;
    private static final String TYPE_CODE = "TEST_CATALOG_STATUS";
    private static final String CACHE_KEY = "smart-mall:catalog:dictionary:v1:" + TYPE_CODE;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_dictionary_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>(
            DockerImageName.parse("redis:7.2.14-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("smart-mall.catalog.dictionary.cache-ttl", () -> "10m");
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @BeforeEach
    void resetState() {
        redisTemplate.delete(CACHE_KEY);
        jdbcTemplate.update("DELETE FROM sys_dict_item WHERE dict_type_id = ?", TYPE_ID);
        jdbcTemplate.update("DELETE FROM sys_dict_type WHERE id = ?", TYPE_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_dict_type
                  (id, type_code, type_name, description, enabled)
                VALUES (?, ?, 'Test catalog status', 'Integration test dictionary', 1)
                """, TYPE_ID, TYPE_CODE);
        jdbcTemplate.update("""
                INSERT INTO sys_dict_item
                  (id, dict_type_id, item_code, item_name, sort_order, enabled)
                VALUES
                  (?, ?, 'SECOND', 'Second item', 20, 1),
                  (?, ?, 'FIRST', 'First item', 10, 1),
                  (?, ?, 'HIDDEN', 'Hidden item', 5, 0)
                """, 9_400_011L, TYPE_ID, 9_400_012L, TYPE_ID, 9_400_013L, TYPE_ID);
    }

    @Test
    void publicReadNormalizesCodeAndReturnsOnlyEnabledItemsInStableOrder() throws Exception {
        mockMvc.perform(get("/api/v1/dictionaries/test_catalog_status/items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.typeCode").value(TYPE_CODE))
                .andExpect(jsonPath("$.data.typeName").value("Test catalog status"))
                .andExpect(jsonPath("$.data.description").value("Integration test dictionary"))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].code").value("FIRST"))
                .andExpect(jsonPath("$.data.items[0].sortOrder").value(10))
                .andExpect(jsonPath("$.data.items[1].code").value("SECOND"));

        String cached = redisTemplate.opsForValue().get(CACHE_KEY);
        assertThat(cached).contains(TYPE_CODE, "FIRST").doesNotContain("HIDDEN");
        assertThat(redisTemplate.getExpire(CACHE_KEY)).isBetween(540L, 600L);
    }

    @Test
    void cacheHitAvoidsMysqlAndCorruptEntryFallsBackAndRepairsCache() throws Exception {
        mockMvc.perform(get("/api/v1/dictionaries/{typeCode}/items", TYPE_CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].name").value("First item"));

        jdbcTemplate.update("""
                UPDATE sys_dict_item SET item_name = 'Updated first item'
                WHERE dict_type_id = ? AND item_code = 'FIRST'
                """, TYPE_ID);
        mockMvc.perform(get("/api/v1/dictionaries/{typeCode}/items", TYPE_CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].name").value("First item"));

        redisTemplate.opsForValue().set(CACHE_KEY, "not-json");
        mockMvc.perform(get("/api/v1/dictionaries/{typeCode}/items", TYPE_CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].name").value("Updated first item"));
        assertThat(redisTemplate.opsForValue().get(CACHE_KEY)).contains("Updated first item");
    }

    @Test
    void disabledOrMissingDictionaryIsNotVisible() throws Exception {
        jdbcTemplate.update("UPDATE sys_dict_type SET enabled = 0 WHERE id = ?", TYPE_ID);

        mockMvc.perform(get("/api/v1/dictionaries/{typeCode}/items", TYPE_CODE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
        mockMvc.perform(get("/api/v1/dictionaries/MISSING_TYPE/items"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    @Test
    void invalidDictionaryCodeReturnsValidationError() throws Exception {
        mockMvc.perform(get("/api/v1/dictionaries/bad-code/items"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
