package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.auth.domain.MobileProtector;
import com.example.smartmall.auth.domain.ProtectedMobile;
import com.example.smartmall.test.JwtTestKeys;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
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
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class UserProfileIT {

    private static final long USER_ID = 9_300_000_000_000_001L;
    private static final long ADMIN_ID = 9_300_000_000_000_002L;
    private static final long INACTIVE_ID = 9_300_000_000_000_003L;
    private static final long CUSTOMER_ROLE_ID = 1L;
    private static final long PLATFORM_ADMIN_ROLE_ID = 5L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_profile_it")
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

    @Autowired
    private AccessTokenIssuer accessTokenIssuer;

    @Autowired
    private MobileProtector mobileProtector;

    @BeforeEach
    void resetState() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_profile_update");
        clearRbacCache();
        deleteTestData();
        createUser(USER_ID, "profile_owner", "顾客昵称", "ACTIVE", true);
        createUser(ADMIN_ID, "profile_admin", "管理员", "ACTIVE", false);
        createUser(INACTIVE_ID, "profile_disabled", "停用用户", "DISABLED", false);
        assignRole(USER_ID, CUSTOMER_ROLE_ID);
        assignRole(ADMIN_ID, PLATFORM_ADMIN_ROLE_ID);
        assignRole(INACTIVE_ID, CUSTOMER_ROLE_ID);
    }

    @AfterEach
    void cleanFailureTrigger() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_profile_update");
    }

    @Test
    void profileEndpointsRequireAuthenticationAndCustomerRole() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(ADMIN_ID, "profile_admin"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void returnsOnlyTheCurrentActiveProfileWithMaskedMobile() throws Exception {
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(USER_ID, "profile_owner"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(Long.toUnsignedString(USER_ID)))
                .andExpect(jsonPath("$.data.username").value("profile_owner"))
                .andExpect(jsonPath("$.data.nickname").value("顾客昵称"))
                .andExpect(jsonPath("$.data.mobileMasked").value("138****8000"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.version").value(0))
                .andExpect(jsonPath("$.data.mobileCipher").doesNotExist())
                .andExpect(jsonPath("$.data.mobile").doesNotExist());
    }

    @Test
    void trimsAndUpdatesNicknameUsingOptimisticLock() throws Exception {
        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(USER_ID, "profile_owner")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"  新昵称  \",\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nickname").value("新昵称"))
                .andExpect(jsonPath("$.data.version").value(1));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT nickname FROM sys_user WHERE id = ?", String.class, USER_ID))
                .isEqualTo("新昵称");
    }

    @Test
    void rejectsStaleVersionWithoutOverwritingCurrentNickname() throws Exception {
        jdbcTemplate.update("UPDATE sys_user SET nickname = '并发更新', version = 2 WHERE id = ?", USER_ID);

        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(USER_ID, "profile_owner")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"旧请求覆盖\",\"version\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT nickname FROM sys_user WHERE id = ?", String.class, USER_ID))
                .isEqualTo("并发更新");
    }

    @Test
    void rejectsInvalidInputBeforeWriting() throws Exception {
        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(USER_ID, "profile_owner")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"   \",\"version\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT nickname FROM sys_user WHERE id = ?", String.class, USER_ID))
                .isEqualTo("顾客昵称");
    }

    @Test
    void inactiveUserCannotAuthenticateForProfileAccess() throws Exception {
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(INACTIVE_ID, "profile_disabled"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));
    }

    @Test
    void databaseFailureRollsBackProfileUpdate() throws Exception {
        jdbcTemplate.execute("""
                CREATE TRIGGER test_reject_profile_update
                BEFORE UPDATE ON sys_user
                FOR EACH ROW
                BEGIN
                  IF NEW.id = %d AND NEW.nickname = '触发失败' THEN
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test profile failure';
                  END IF;
                END
                """.formatted(USER_ID));

        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(USER_ID, "profile_owner")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"触发失败\",\"version\":0}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("ERR-017"));

        assertThat(jdbcTemplate.queryForMap(
                "SELECT nickname, version FROM sys_user WHERE id = ?", USER_ID))
                .containsEntry("nickname", "顾客昵称")
                .containsEntry("version", 0L);
    }

    private void createUser(
            long userId,
            String username,
            String nickname,
            String status,
            boolean withMobile) {
        ProtectedMobile mobile = withMobile ? mobileProtector.protect("13800138000") : null;
        jdbcTemplate.update("""
                INSERT INTO sys_user
                  (id, username, mobile_cipher, mobile_hash, password_hash, nickname, status)
                VALUES (?, ?, ?, ?, '$2a$12$test-only-unused-hash', ?, ?)
                """, userId, username,
                mobile == null ? null : mobile.cipherText(),
                mobile == null ? null : mobile.lookupHash(),
                nickname, status);
    }

    private void assignRole(long userId, long roleId) {
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, ?, NULL)
                """, userId, roleId);
    }

    private String token(long userId, String username) {
        return accessTokenIssuer.issue(userId, username, List.of("JWT_CLAIM_IS_NOT_AUTHORITY")).value();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private void clearRbacCache() {
        Set<String> keys = redisTemplate.keys("smart-mall:rbac:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    private void deleteTestData() {
        for (long userId : List.of(USER_ID, ADMIN_ID, INACTIVE_ID)) {
            jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", userId);
        }
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
