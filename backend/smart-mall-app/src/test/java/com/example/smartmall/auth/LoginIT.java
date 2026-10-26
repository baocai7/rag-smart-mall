package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.shared.api.ApiHeaders;
import com.example.smartmall.auth.application.RbacService;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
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
import org.testcontainers.DockerClientFactory;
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
    private static final String ORIGIN = "http://localhost:5173";
    private static final String REFRESH_COOKIE = "smart_mall_refresh";
    private static final String CSRF_COOKIE = "smart_mall_csrf";
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");
    private static final long NO_ACCESS_ROLE_ID = 9_000_000_000_000_001L;
    private static final String NO_ACCESS_ROLE = "LOGIN_TEST_NO_ACCESS";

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
    private ObjectMapper objectMapper;

    @Autowired
    private RbacService rbacService;

    @BeforeEach
    void resetState() throws Exception {
        Set<String> rateKeys = redisTemplate.keys("smart-mall:rate:login:*");
        if (rateKeys != null && !rateKeys.isEmpty()) {
            redisTemplate.delete(rateKeys);
        }
        Set<String> rbacKeys = redisTemplate.keys("smart-mall:rbac:*");
        if (rbacKeys != null && !rbacKeys.isEmpty()) {
            redisTemplate.delete(rbacKeys);
        }
        jdbcTemplate.update("""
                DELETE ur FROM sys_user_role ur
                JOIN sys_user u ON u.id = ur.user_id
                WHERE u.username = ?
                """, USERNAME);
        jdbcTemplate.update("DELETE FROM sys_user WHERE username = ?", USERNAME);
        jdbcTemplate.update("DELETE FROM sys_role WHERE role_code = ?", NO_ACCESS_ROLE);
        registerUser();
        jdbcTemplate.update("""
                DELETE FROM sys_auth_session
                WHERE user_id = (SELECT id FROM sys_user WHERE username = ?)
                """, USERNAME);
    }

    @Test
    void usernameAndPhoneLoginSucceedAndIssueDay13Tokens() throws Exception {
        mockMvc.perform(login(USERNAME.toUpperCase(), PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.user.username").value(USERNAME))
                .andExpect(jsonPath("$.data.user.roles[0]").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.accessToken").isString())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").isNumber())
                .andExpect(jsonPath("$.data.csrfToken").isString())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE));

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
    void loginFailsClosedWithSanitized503WhenRedisRateLimiterIsUnavailable() throws Exception {
        DockerClientFactory.instance().client().pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            mockMvc.perform(login(USERNAME, PASSWORD))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("ERR-009"))
                    .andExpect(jsonPath("$.message").value(
                            "Authentication service is temporarily unavailable."));
        } finally {
            DockerClientFactory.instance().client().unpauseContainerCmd(REDIS.getContainerId()).exec();
        }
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

    @Test
    void accessTokenAuthenticatesMeAndTamperingIsRejected() throws Exception {
        BrowserSession session = loginSession();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(USERNAME))
                .andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.permissions", hasItem("catalog:read")))
                .andExpect(jsonPath("$.data.permissions", hasItem("cart:manage-own")));

        String[] tokenParts = session.accessToken().split("\\.");
        byte[] tamperedSignature = Base64.getUrlDecoder().decode(tokenParts[2]);
        tamperedSignature[0] ^= 1;
        String tampered = tokenParts[0] + "." + tokenParts[1] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(tamperedSignature);
        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));
    }

    @Test
    void rbacCacheUsesMysqlAsSourceAndSupportsExplicitInvalidation() throws Exception {
        BrowserSession session = loginSession();
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, USERNAME);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permissions", hasItem("cart:manage-own")));

        jdbcTemplate.update("""
                DELETE rp FROM sys_role_permission rp
                JOIN sys_role r ON r.id = rp.role_id
                JOIN sys_permission p ON p.id = rp.permission_id
                WHERE r.role_code = 'CUSTOMER'
                  AND p.permission_code = 'cart:manage-own'
                """);
        try {
            mockMvc.perform(get("/api/v1/auth/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.permissions", hasItem("cart:manage-own")));

            rbacService.invalidate(userId);
            mockMvc.perform(get("/api/v1/auth/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.permissions", not(hasItem("cart:manage-own"))));
        } finally {
            jdbcTemplate.update("""
                    INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
                    SELECT r.id, p.id
                    FROM sys_role r
                    JOIN sys_permission p ON p.permission_code = 'cart:manage-own'
                    WHERE r.role_code = 'CUSTOMER'
                    """);
            rbacService.invalidate(userId);
        }
    }

    @Test
    void staleJwtRolesCannotBypassDatabaseBackedMethodAuthorization() throws Exception {
        BrowserSession session = loginSession();
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, USERNAME);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
        jdbcTemplate.update("""
                INSERT INTO sys_role
                  (id, role_code, role_name, description, built_in, status)
                VALUES (?, ?, 'Login test no access', 'Integration-test role', 0, 'ACTIVE')
                """, NO_ACCESS_ROLE_ID, NO_ACCESS_ROLE);
        jdbcTemplate.update(
                "INSERT INTO sys_user_role (user_id, role_id) VALUES (?, ?)",
                userId,
                NO_ACCESS_ROLE_ID);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void disabledAccountCannotUseAnUnexpiredAccessTokenAfterCacheInvalidation() throws Exception {
        BrowserSession session = loginSession();
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, USERNAME);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                .andExpect(status().isOk());

        jdbcTemplate.update("UPDATE sys_user SET status = 'DISABLED' WHERE id = ?", userId);
        rbacService.invalidate(userId);
        try {
            mockMvc.perform(get("/api/v1/auth/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("ERR-004"));
        } finally {
            jdbcTemplate.update("UPDATE sys_user SET status = 'ACTIVE' WHERE id = ?", userId);
            rbacService.invalidate(userId);
        }
    }

    @Test
    void refreshRotatesTokenAndReplayRevokesTheWholeFamily() throws Exception {
        BrowserSession original = loginSession();
        String familyId = jdbcTemplate.queryForObject("""
                SELECT s.token_family_id
                FROM sys_auth_session s
                JOIN sys_user u ON u.id = s.user_id
                WHERE u.username = ? AND s.status = 'ACTIVE'
                """, String.class, USERNAME);

        MvcResult refreshedResult = mockMvc.perform(refresh(original, ORIGIN, original.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isString())
                .andReturn();
        BrowserSession refreshed = browserSession(refreshedResult);

        assertThat(refreshed.refreshToken()).isNotEqualTo(original.refreshToken());
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_auth_session
                WHERE token_family_id = ? AND status = 'ROTATED'
                """, Integer.class, familyId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_auth_session
                WHERE token_family_id = ? AND status = 'ACTIVE'
                """, Integer.class, familyId)).isEqualTo(1);

        mockMvc.perform(refresh(original, ORIGIN, original.csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_auth_session
                WHERE token_family_id = ? AND status = 'REVOKED'
                """, Integer.class, familyId)).isEqualTo(2);
        mockMvc.perform(refresh(refreshed, ORIGIN, refreshed.csrfToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshRejectsMissingCsrfAndUntrustedOriginWithoutRotating() throws Exception {
        BrowserSession session = loginSession();

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(session.cookies())
                        .header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        mockMvc.perform(refresh(session, "https://evil.example", session.csrfToken()))
                .andExpect(status().isForbidden());

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM sys_auth_session s
                JOIN sys_user u ON u.id = s.user_id
                WHERE u.username = ? AND s.status = 'ACTIVE'
                """, Integer.class, USERNAME)).isEqualTo(1);
    }

    @Test
    void logoutRevokesFamilyAndClearsBothCookies() throws Exception {
        BrowserSession session = loginSession();

        MvcResult logout = mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(session.cookies())
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(ApiHeaders.CSRF_TOKEN, session.csrfToken()))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(logout.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .hasSize(3)
                .allSatisfy(header -> assertThat(header).contains("Max-Age=0"));
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM sys_auth_session s
                JOIN sys_user u ON u.id = s.user_id
                WHERE u.username = ? AND s.status = 'REVOKED'
                """, Integer.class, USERNAME)).isEqualTo(1);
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

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder refresh(
            BrowserSession session,
            String origin,
            String csrfToken) {
        return post("/api/v1/auth/refresh")
                .cookie(session.cookies())
                .header(HttpHeaders.ORIGIN, origin)
                .header(ApiHeaders.CSRF_TOKEN, csrfToken);
    }

    private BrowserSession loginSession() throws Exception {
        MvcResult result = mockMvc.perform(login(USERNAME, PASSWORD))
                .andExpect(status().isOk())
                .andReturn();
        List<String> setCookies = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(setCookies).anySatisfy(header -> assertThat(header)
                .startsWith(REFRESH_COOKIE + "=")
                .contains("HttpOnly", "SameSite=Strict", "Path=/api/v1/auth"));
        assertThat(setCookies).anySatisfy(header -> assertThat(header)
                .startsWith(CSRF_COOKIE + "=")
                .doesNotContain("HttpOnly")
                .contains("SameSite=Strict", "Path=/;")
                .doesNotContain("Max-Age=0"));
        return browserSession(result);
    }

    private BrowserSession browserSession(MvcResult result) throws Exception {
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return new BrowserSession(
                json.path("data").path("accessToken").asText(),
                cookieValue(result, REFRESH_COOKIE),
                cookieValue(result, CSRF_COOKIE));
    }

    private String cookieValue(MvcResult result, String name) {
        String prefix = name + "=";
        return result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(header -> header.startsWith(prefix))
                .filter(header -> !header.contains("Max-Age=0"))
                .map(header -> header.substring(prefix.length(), header.indexOf(';')))
                .findFirst()
                .orElseThrow();
    }

    private String errorSignature(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(body);
        return json.path("code").asText() + "|" + json.path("message").asText();
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private record BrowserSession(String accessToken, String refreshToken, String csrfToken) {

        Cookie[] cookies() {
            return new Cookie[] {
                new Cookie(REFRESH_COOKIE, refreshToken),
                new Cookie(CSRF_COOKIE, csrfToken)
            };
        }
    }
}
