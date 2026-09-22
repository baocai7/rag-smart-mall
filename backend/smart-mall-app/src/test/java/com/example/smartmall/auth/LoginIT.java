package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class LoginIT {

    private static final String USERNAME = "login_user";
    private static final String PHONE = "13600136000";
    private static final String PASSWORD = "correct-horse-battery-staple";
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_login_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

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
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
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
    void resetState() throws Exception {
        Set<String> rateKeys = redisTemplate.keys("smart-mall:rate:login:*");
        if (rateKeys != null && !rateKeys.isEmpty()) {
            redisTemplate.delete(rateKeys);
        }
        jdbcTemplate.update("""
                DELETE ur FROM sys_user_role ur
                JOIN sys_user u ON u.id = ur.user_id
                WHERE u.username = ?
                """, USERNAME);
        jdbcTemplate.update("DELETE FROM sys_user WHERE username = ?", USERNAME);
        registerUser();
    }

    @Test
    void usernameAndPhoneLoginSucceedWithoutIssuingDay13Tokens() throws Exception {
        mockMvc.perform(login(USERNAME.toUpperCase(), PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.user.username").value(USERNAME))
                .andExpect(jsonPath("$.data.user.roles[0]").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.accessToken").doesNotExist());

        mockMvc.perform(login(PHONE, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.username").value(USERNAME));

        var state = jdbcTemplate.queryForMap("""
                SELECT failed_login_count, failed_login_window_started_at, locked_until, last_login_at
                FROM sys_user WHERE username = ?
                """, USERNAME);
        assertThat(((Number) state.get("failed_login_count")).intValue()).isZero();
        assertThat(state.get("failed_login_window_started_at")).isNull();
        assertThat(state.get("locked_until")).isNull();
        assertThat(state.get("last_login_at")).isNotNull();

        Set<String> rateKeys = redisTemplate.keys("smart-mall:rate:login:*");
        assertThat(rateKeys).isNotNull().isNotEmpty();
        assertThat(rateKeys).allSatisfy(key -> assertThat(key)
                .doesNotContain(USERNAME, PHONE, "127.0.0.1"));
    }

    @Test
    void unknownAccountAndWrongPasswordUseTheSameResponse() throws Exception {
        MvcResult unknown = mockMvc.perform(login("unknown_account", "wrong-password"))
                .andExpect(status().isUnauthorized())
                .andReturn();
        MvcResult wrong = mockMvc.perform(login(USERNAME, "wrong-password"))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertThat(errorSignature(unknown)).isEqualTo(errorSignature(wrong));
        assertThat(errorSignature(wrong)).isEqualTo("ERR-004|Account or password is incorrect.");
    }

    @Test
    void fifthFailureLocksAccountAndCorrectPasswordRemainsGenericUnauthorized() throws Exception {
        for (int attempt = 1; attempt <= 5; attempt++) {
            mockMvc.perform(login(USERNAME, "wrong-password-" + attempt))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("ERR-004"));
        }

        var state = jdbcTemplate.queryForMap("""
                SELECT status, failed_login_count, failed_login_window_started_at, locked_until
                FROM sys_user WHERE username = ?
                """, USERNAME);
        assertThat(state.get("status")).isEqualTo("LOCKED");
        assertThat(((Number) state.get("failed_login_count")).intValue()).isEqualTo(5);
        assertThat(state.get("failed_login_window_started_at")).isNotNull();
        assertThat(state.get("locked_until")).isNotNull();

        mockMvc.perform(login(USERNAME, PASSWORD))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Account or password is incorrect."));
    }

    @Test
    void expiredFailureWindowStartsANewCounterAndSuccessClearsIt() throws Exception {
        jdbcTemplate.update("""
                UPDATE sys_user
                SET failed_login_count = 4,
                    failed_login_window_started_at = ?,
                    status = 'ACTIVE',
                    locked_until = NULL
                WHERE username = ?
                """, LocalDateTime.now(ZoneOffset.UTC).minusMinutes(16), USERNAME);

        mockMvc.perform(login(USERNAME, "wrong-password"))
                .andExpect(status().isUnauthorized());
        Integer countAfterExpiredWindow = jdbcTemplate.queryForObject(
                "SELECT failed_login_count FROM sys_user WHERE username = ?",
                Integer.class,
                USERNAME);
        assertThat(countAfterExpiredWindow).isEqualTo(1);

        mockMvc.perform(login(USERNAME, PASSWORD)).andExpect(status().isOk());
        Integer countAfterSuccess = jdbcTemplate.queryForObject(
                "SELECT failed_login_count FROM sys_user WHERE username = ?",
                Integer.class,
                USERNAME);
        assertThat(countAfterSuccess).isZero();
    }

    @Test
    void spoofedForwardedIpCannotBypassAtomicRedisLimit() throws Exception {
        for (int attempt = 1; attempt <= 20; attempt++) {
            mockMvc.perform(login("unknown_" + attempt, "wrong-password")
                            .header("X-Forwarded-For", "198.51.100." + attempt))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(login("unknown_21", "wrong-password")
                        .header("X-Forwarded-For", "203.0.113.21"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.code").value("ERR-008"));
    }

    private void registerUser() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "phone": "%s",
                                  "password": "%s",
                                  "agree": true
                                }
                                """.formatted(USERNAME, PHONE, PASSWORD)))
                .andExpect(status().isCreated());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder login(
            String account,
            String password) {
        return post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"account":"%s","password":"%s"}
                        """.formatted(account, password));
    }

    private String errorSignature(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        com.fasterxml.jackson.databind.JsonNode json = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(body);
        return json.path("code").asText() + "|" + json.path("message").asText();
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
