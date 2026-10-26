package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.test.JwtTestKeys;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = {"smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false"})
@AutoConfigureMockMvc
@Testcontainers
@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
class AdminRoleManagementIT {

    @Autowired private javax.sql.DataSource faultDataSource;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.example.smartmall.auth.infrastructure.JdbcUserRoleAdministrationRepository faultRepository;

    private static final long ADMIN_A_ID = 9_100_000_000_000_001L;
    private static final long ADMIN_B_ID = 9_100_000_000_000_002L;
    private static final long CUSTOMER_ID = 9_100_000_000_000_003L;
    private static final long CUSTOMER_B_ID = 9_100_000_000_000_004L;
    private static final long CUSTOMER_ROLE_ID = 1L;
    private static final long CUSTOMER_SERVICE_ROLE_ID = 2L;
    private static final long PLATFORM_ADMIN_ROLE_ID = 5L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");
    private static final long[] TEST_USER_IDS = {
        ADMIN_A_ID, ADMIN_B_ID, CUSTOMER_ID, CUSTOMER_B_ID
    };

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_admin_role_it")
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

    @BeforeEach
    void resetState() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_role_audit");
        clearRbacCache();
        deleteTestData();
        createUser(ADMIN_A_ID, "admin_role_a", "ACTIVE");
        createUser(ADMIN_B_ID, "admin_role_b", "ACTIVE");
        createUser(CUSTOMER_ID, "role_customer_a", "ACTIVE");
        createUser(CUSTOMER_B_ID, "role_customer_b", "ACTIVE");
        assignRole(ADMIN_A_ID, PLATFORM_ADMIN_ROLE_ID);
        assignRole(ADMIN_B_ID, PLATFORM_ADMIN_ROLE_ID);
        assignRole(CUSTOMER_ID, CUSTOMER_ROLE_ID);
        assignRole(CUSTOMER_B_ID, CUSTOMER_ROLE_ID);
    }

    @AfterEach
    void cleanFailureTrigger() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_role_audit");
    }

    @Test
    void userWithoutRbacPermissionIsDeniedWithoutWriting() throws Exception {
        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(CUSTOMER_B_ID, "role_customer_b"),
                        "CUSTOMER_SERVICE"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER");
        assertThat(auditCount(CUSTOMER_ID)).isZero();
    }

    @Test
    void administratorReplacesRolesRevokesSessionsInvalidatesCacheAndWritesRedactedAudit()
            throws Exception {
        String targetToken = token(CUSTOMER_ID, "role_customer_a");
        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(targetToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER"));
        insertSession(101L, CUSTOMER_ID, "01TESTFAMILYA0000000000000", "active", "ACTIVE");
        insertSession(102L, CUSTOMER_ID, "01TESTFAMILYA0000000000000", "rotated", "ROTATED");
        insertSession(103L, CUSTOMER_ID, "01TESTFAMILYB0000000000000", "revoked", "REVOKED");

        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"),
                        "CUSTOMER_SERVICE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.userId").value(Long.toString(CUSTOMER_ID)))
                .andExpect(jsonPath("$.data.roleCodes[0]").value("CUSTOMER_SERVICE"))
                .andExpect(jsonPath("$.data.changed").value(true));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(targetToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER_SERVICE"))
                .andExpect(jsonPath("$.data.permissions[?(@ == 'cs-conversation:read')]").exists())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'cart:manage-own')]").doesNotExist());

        assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER_SERVICE");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_auth_session
                WHERE user_id = ? AND status = 'REVOKED' AND revoked_at IS NOT NULL
                """, Integer.class, CUSTOMER_ID)).isEqualTo(2);

        var audit = jdbcTemplate.queryForMap("""
                SELECT actor_user_id, actor_role_code, action_code, result_code,
                       CAST(before_json AS CHAR) AS before_json,
                       CAST(after_json AS CHAR) AS after_json,
                       ip_hash, user_agent_hash
                FROM sys_audit_log
                WHERE target_type = 'SYS_USER' AND target_id = ?
                """, Long.toString(CUSTOMER_ID));
        assertThat(((Number) audit.get("actor_user_id")).longValue()).isEqualTo(ADMIN_A_ID);
        assertThat(audit.get("actor_role_code")).isEqualTo("PLATFORM_ADMIN");
        assertThat(audit.get("action_code")).isEqualTo("USER_ROLES_REPLACED");
        assertThat(audit.get("result_code")).isEqualTo("SUCCESS");
        assertThat((String) audit.get("before_json")).contains("CUSTOMER").doesNotContain("role_customer_a");
        assertThat((String) audit.get("after_json")).contains("CUSTOMER_SERVICE").doesNotContain("admin_role_a");
        assertThat(audit.get("ip_hash")).isNull();
        assertThat(audit.get("user_agent_hash")).isNull();
    }

    @Test
    void invalidRoleRollsBackWithoutRevokingSessionOrWritingAudit() throws Exception {
        insertSession(201L, CUSTOMER_ID, "01TESTFAMILYC0000000000000", "invalid-role", "ACTIVE");

        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"),
                        "UNKNOWN_ROLE"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));

        assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER");
        assertThat(sessionStatus(201L)).isEqualTo("ACTIVE");
        assertThat(auditCount(CUSTOMER_ID)).isZero();
    }

    @Test
    void missingUserReturnsNotFound() throws Exception {
        mockMvc.perform(replaceRoles(9_199_999_999_999_999L,
                        token(ADMIN_A_ID, "admin_role_a"), "CUSTOMER"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    @Test
    void lastActivePlatformAdministratorCannotBeDemoted() throws Exception {
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", ADMIN_B_ID);
        assignRole(ADMIN_B_ID, CUSTOMER_ROLE_ID);

        mockMvc.perform(replaceRoles(ADMIN_A_ID, token(ADMIN_A_ID, "admin_role_a"),
                        "CUSTOMER"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(roleCodes(ADMIN_A_ID)).containsExactly("PLATFORM_ADMIN");
        assertThat(auditCount(ADMIN_A_ID)).isZero();
    }

    @Test
    void concurrentMutualDemotionAllowsOnlyOneSuccess() throws Exception {
        String adminAToken = token(ADMIN_A_ID, "admin_role_a");
        String adminBToken = token(ADMIN_B_ID, "admin_role_b");
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> demoteA = executor.submit(() -> {
                start.await();
                return responseStatus(replaceRoles(ADMIN_A_ID, adminBToken, "CUSTOMER"));
            });
            Future<Integer> demoteB = executor.submit(() -> {
                start.await();
                return responseStatus(replaceRoles(ADMIN_B_ID, adminAToken, "CUSTOMER"));
            });

            assertThat(List.of(demoteA.get(), demoteB.get()))
                    .containsExactlyInAnyOrder(200, 409);
        } finally {
            executor.shutdownNow();
        }

        assertThat(activePlatformAdministratorCount()).isEqualTo(1);
        assertThat(auditCount(ADMIN_A_ID) + auditCount(ADMIN_B_ID)).isEqualTo(1);
    }

    @Test
    void auditWriteFailureRollsBackRolesAndSessionRevocation() throws Exception {
        insertSession(301L, CUSTOMER_ID, "01TESTFAMILYD0000000000000", "audit-failure", "ACTIVE");
        jdbcTemplate.execute("""
                CREATE TRIGGER test_reject_role_audit
                BEFORE INSERT ON sys_audit_log
                FOR EACH ROW
                SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test audit failure'
                """);

        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"),
                        "CUSTOMER_SERVICE"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("ERR-017"));

        assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER");
        assertThat(sessionStatus(301L)).isEqualTo("ACTIVE");
        assertThat(auditCount(CUSTOMER_ID)).isZero();
    }

    @Test
    void replacingRolesWithSameSetIsIdempotent() throws Exception {
        insertSession(401L, CUSTOMER_ID, "01TESTFAMILYE0000000000000", "no-change", "ACTIVE");

        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"),
                        "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.changed").value(false));

        assertThat(sessionStatus(401L)).isEqualTo("ACTIVE");
        assertThat(auditCount(CUSTOMER_ID)).isZero();
    }

    @Test
    void connectionLostBeforeAuditRollsBackRolesSessionsAndCacheThenRecovers() throws Exception {
        insertSession(501L, CUSTOMER_ID, "01TESTFAMILYE0000000000000", "disconnect", "ACTIVE");
        String target = token(CUSTOMER_ID, "role_customer_a");
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(target)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER"));
        var armed = new java.util.concurrent.atomic.AtomicBoolean(true);
        org.mockito.Mockito.doAnswer(call -> {
            if (armed.compareAndSet(true, false)) {
                assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER_SERVICE");
                assertThat(sessionStatus(501L)).isEqualTo("REVOKED");
                com.example.smartmall.test.MySqlTransactionDisconnect.killCurrentTransaction(jdbcTemplate, faultDataSource);
            }
            return call.callRealMethod();
        }).when(faultRepository).appendRoleChangeAudit(org.mockito.ArgumentMatchers.any());
        var response = mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"), "CUSTOMER_SERVICE"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ERR-009"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Retry-After", "1"))
                .andReturn().getResponse().getContentAsString();
        assertThat(armed).isFalse();
        assertThat(response).doesNotContain("jdbc:mysql", "smart_mall_test", "Communications link");
        assertThat(roleCodes(CUSTOMER_ID)).containsExactly("CUSTOMER");
        assertThat(sessionStatus(501L)).isEqualTo("ACTIVE");
        assertThat(auditCount(CUSTOMER_ID)).isZero();
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(target)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER"));
        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"), "CUSTOMER_SERVICE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.changed").value(true));
        mockMvc.perform(replaceRoles(CUSTOMER_ID, token(ADMIN_A_ID, "admin_role_a"), "CUSTOMER_SERVICE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.changed").value(false));
        assertThat(sessionStatus(501L)).isEqualTo("REVOKED");
        assertThat(auditCount(CUSTOMER_ID)).isEqualTo(1);
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(target)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER_SERVICE"));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder replaceRoles(
            long userId,
            String accessToken,
            String... roleCodes) {
        String roles = java.util.Arrays.stream(roleCodes)
                .map(role -> "\"" + role + "\"")
                .collect(java.util.stream.Collectors.joining(","));
        return put("/api/v1/admin/users/{userId}/roles", userId)
                .header(HttpHeaders.AUTHORIZATION, bearer(accessToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"roleCodes\":[" + roles + "]}");
    }

    private int responseStatus(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
            throws Exception {
        MvcResult result = mockMvc.perform(request).andReturn();
        return result.getResponse().getStatus();
    }

    private String token(long userId, String username) {
        return accessTokenIssuer.issue(
                userId, username, List.of("JWT_CLAIM_IS_NOT_AUTHORITY")).value();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private void createUser(long userId, String username, String status) {
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, '$2a$12$test-only-unused-hash', ?, ?)
                """, userId, username, username, status);
    }

    private void assignRole(long userId, long roleId) {
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, ?, NULL)
                """, userId, roleId);
    }

    private void insertSession(
            long sessionId,
            long userId,
            String familyId,
            String tokenSeed,
            String status) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        jdbcTemplate.update("""
                INSERT INTO sys_auth_session
                  (id, user_id, token_family_id, refresh_token_hash, status, expires_at, created_at)
                VALUES (?, ?, ?, UNHEX(SHA2(?, 256)), ?, ?, ?)
                """, sessionId, userId, familyId, tokenSeed, status, now.plusDays(1), now.minusMinutes(1));
    }

    private List<String> roleCodes(long userId) {
        return jdbcTemplate.queryForList("""
                SELECT r.role_code
                FROM sys_user_role ur
                JOIN sys_role r ON r.id = ur.role_id
                WHERE ur.user_id = ?
                ORDER BY r.role_code
                """, String.class, userId);
    }

    private String sessionStatus(long sessionId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM sys_auth_session WHERE id = ?", String.class, sessionId);
    }

    private int auditCount(long targetUserId) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_audit_log
                WHERE target_type = 'SYS_USER' AND target_id = ?
                """, Integer.class, Long.toString(targetUserId));
    }

    private int activePlatformAdministratorCount() {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM sys_user_role ur
                JOIN sys_user u ON u.id = ur.user_id
                WHERE ur.role_id = ? AND u.status = 'ACTIVE' AND u.deleted_at IS NULL
                """, Integer.class, PLATFORM_ADMIN_ROLE_ID);
    }

    private void clearRbacCache() {
        Set<String> keys = redisTemplate.keys("smart-mall:rbac:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    private void deleteTestData() {
        for (long userId : TEST_USER_IDS) {
            jdbcTemplate.update(
                    "DELETE FROM sys_audit_log WHERE actor_user_id = ? OR target_id = ?",
                    userId,
                    Long.toString(userId));
            jdbcTemplate.update("DELETE FROM sys_auth_session WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", userId);
        }
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
