package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;

import com.example.smartmall.admin.infrastructure.JdbcAlertEventRepository;
import com.example.smartmall.auth.domain.RbacCache;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Execution needs approval for new isolated MySQL/Redis containers, synthetic fixture
 * changes and their Testcontainers cleanup. Spies delegate actual JDBC operations and
 * coordinate committed revocation only; they never return invented business results.
 */
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "spring.datasource.hikari.maximum-pool-size=3", "spring.datasource.hikari.minimum-idle=3",
        "spring.datasource.hikari.connection-timeout=500", "smart-mall.security.rbac.cache-ttl=10m",
        "smart-mall.search.product-cleanup.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false", "smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.infrastructure.minio.access-key=synthetic", "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=",
        "spring.elasticsearch.uris=http://127.0.0.1:1", "management.health.elasticsearch.enabled=false",
        "spring.data.redis.repositories.enabled=false", "spring.data.redis.ssl.enabled=false",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk="
})
class AlertAuthorityHttpIT {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PASSWORD = "SyntheticAlerts955001!";
    private static final long ADMIN = 955001, CUSTOM = 955002, CUSTOMER = 955003, COLD = 955004, HOLDER = 955005;
    private static final long CUSTOM_ROLE = 955101, SPARE_ROLE = 955102;
    private static final long CUSTOM_ALERT = 955201, ADMIN_ALERT = 955202, RACE_ALERT = 955203;
    private static final String ROLE = "ZZ_ALERT_OPERATOR";
    private static final String REVOKED_PERMISSION = "synthetic:alert:955001-revoked";

    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withDatabaseName("alert_authority_http_it")
            .withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(name -> false).withExposedPorts(6379);

    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired RbacCache rbac;
    @Autowired HikariDataSource pool;
    @MockitoSpyBean JdbcAlertEventRepository alerts;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final List<Map<String, Object>> observations = new ArrayList<>();
    private final Map<String, Object> facts = new LinkedHashMap<>();
    private boolean completed;

    @Test @Timeout(120)
    void currentDatabaseGrantsGovernWarmJwtReadsActionsAndActualAuditRole() throws Exception {
        fixtures();
        String admin = login(ADMIN), custom = login(CUSTOM), customer = login(CUSTOMER), cold = login(COLD);
        request("anonymous-list", null, "GET", base(), 401);
        request("customer-list", customer, "GET", base(), 403);
        request("customer-ack", customer, "POST", action(CUSTOM_ALERT, "acknowledgement"), 403);
        request("warm-administrator-list", admin, "GET", base(), 200);
        request("explicit-permission-custom-role-list", custom, "GET", base(), 200);
        warm(ADMIN, "PLATFORM_ADMIN");
        warm(CUSTOM, ROLE);

        jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=?", CUSTOM);
        try { rejected("disabled-user", custom); }
        finally { jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=?", CUSTOM); }
        jdbc.update("UPDATE sys_user SET deleted_at=CURRENT_TIMESTAMP(3) WHERE id=?", CUSTOM);
        try { rejected("soft-deleted-user", custom); }
        finally { jdbc.update("UPDATE sys_user SET deleted_at=NULL WHERE id=?", CUSTOM); }
        jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE id=?", CUSTOM_ROLE);
        try { rejected("disabled-authorizing-role", custom); }
        finally { jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE id=?", CUSTOM_ROLE); }

        long customerRole = roleId("CUSTOMER");
        jdbc.update("UPDATE sys_user_role SET role_id=? WHERE user_id=? AND role_id=?", customerRole, CUSTOM, CUSTOM_ROLE);
        try { rejected("removed-user-role-mapping", custom); }
        finally { jdbc.update("UPDATE sys_user_role SET role_id=? WHERE user_id=? AND role_id=?", CUSTOM_ROLE, CUSTOM, customerRole); }
        jdbc.update("UPDATE sys_role_permission SET role_id=? WHERE role_id=?", SPARE_ROLE, CUSTOM_ROLE);
        try { rejected("removed-role-permission-mapping", custom); }
        finally { jdbc.update("UPDATE sys_role_permission SET role_id=? WHERE role_id=?", CUSTOM_ROLE, SPARE_ROLE); }
        revokePermission();
        try { rejected("renamed-current-permission", custom); }
        finally { restorePermission(); }
        request("same-jwt-after-grant-restoration", custom, "GET", base(), 200);

        long adminRole = roleId("PLATFORM_ADMIN");
        jdbc.update("UPDATE sys_user_role SET user_id=? WHERE user_id=? AND role_id=?", HOLDER, ADMIN, adminRole);
        try {
            warm(ADMIN, "PLATFORM_ADMIN");
            rejected("cached-admin-current-database-customer-only", admin);
        } finally {
            jdbc.update("UPDATE sys_user_role SET user_id=? WHERE user_id=? AND role_id=?", ADMIN, HOLDER, adminRole);
        }
        request("same-admin-jwt-after-restoration", admin, "GET", base(), 200);

        var customAck = request("custom-role-can-acknowledge", custom, "POST", action(CUSTOM_ALERT, "acknowledgement"), 200);
        audit(CUSTOM_ALERT, CUSTOM, ROLE, "ALERT_ACKNOWLEDGED", customAck);
        var customClose = request("custom-role-can-close", custom, "POST", action(CUSTOM_ALERT, "closure"), 200);
        audit(CUSTOM_ALERT, CUSTOM, ROLE, "ALERT_CLOSED", customClose);
        assertThat(rbac.find(ADMIN).orElseThrow().roles()).contains("CUSTOMER", "PLATFORM_ADMIN");
        var adminAck = request("multi-role-admin-acknowledgement-audit", admin, "POST", action(ADMIN_ALERT, "acknowledgement"), 200);
        audit(ADMIN_ALERT, ADMIN, "PLATFORM_ADMIN", "ALERT_ACKNOWLEDGED", adminAck);
        var adminClose = request("multi-role-admin-closure-audit", admin, "POST", action(ADMIN_ALERT, "closure"), 200);
        audit(ADMIN_ALERT, ADMIN, "PLATFORM_ADMIN", "ALERT_CLOSED", adminClose);

        revokeAfterRead(custom);
        revokeAfterAcknowledgement(custom);
        revokeAfterClosure(custom);

        warm(ADMIN, "PLATFORM_ADMIN");
        rbac.invalidate(COLD);
        assertThat(rbac.find(COLD)).isEmpty();
        try (var one = pool.getConnection(); var two = pool.getConnection(); var three = pool.getConnection()) {
            assertThat(one.isClosed() || two.isClosed() || three.isClosed()).isFalse();
            request("warm-rbac-current-db-unavailable", admin, "GET", base(), 503);
            request("warm-rbac-action-db-unavailable", admin, "POST", action(RACE_ALERT, "acknowledgement"), 503);
            request("cold-rbac-db-unavailable", cold, "GET", base(), 503);
        }
        request("warm-rbac-db-recovery", admin, "GET", base(), 200);
        request("cold-rbac-db-recovery", cold, "GET", base(), 200);
        assertState(RACE_ALERT, "CLOSED", 2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='ALERT_EVENT'", Integer.class)).isEqualTo(6);
        for (String table : List.of("ai_chat_message", "ai_trace", "ops_index_job", "ops_outbox_event"))
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class)).as(table).isZero();
        facts.put("successfulAlertAudits", 6);
        facts.put("applicationHttpRequestsIncludingLogins", observations.size());
        facts.put("modelRequests", 0);
        completed = true;
    }

    private void rejected(String name, String token) throws Exception {
        warm(name.startsWith("cached-admin-") ? ADMIN : CUSTOM,
                name.startsWith("cached-admin-") ? "PLATFORM_ADMIN" : ROLE);
        request(name + "-list", token, "GET", base(), 403);
        request(name + "-acknowledge", token, "POST", action(CUSTOM_ALERT, "acknowledgement"), 403);
        request(name + "-close", token, "POST", action(CUSTOM_ALERT, "closure"), 403);
        assertState(CUSTOM_ALERT, "OPEN", 0);
        assertThat(jdbc.queryForObject("SELECT acknowledged_by FROM ops_alert_event WHERE id=?", Long.class, CUSTOM_ALERT)).isNull();
        assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, CUSTOM_ALERT)).isNull();
        assertThat(jdbc.queryForObject("SELECT closed_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, CUSTOM_ALERT)).isNull();
    }

    private void revokeAfterRead(String token) throws Exception {
        AtomicBoolean once = new AtomicBoolean(true);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            if (once.compareAndSet(true, false)) independentRevocation("read");
            return result;
        }).when(alerts).find(any(), any(), any(), anyInt());
        try {
            request("committed-revocation-after-real-list-read", token, "GET", base(), 403);
            assertThat(once).isFalse();
        } finally {
            restorePermission();
            doCallRealMethod().when(alerts).find(any(), any(), any(), anyInt());
        }
        request("list-after-read-revocation-recovery", token, "GET", base(), 200);
    }

    private void revokeAfterAcknowledgement(String token) throws Exception {
        AtomicBoolean once = new AtomicBoolean(true);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            if (once.compareAndSet(true, false)) {
                assertState(RACE_ALERT, "ACKNOWLEDGED", 0);
                independentRevocation("acknowledgement");
            }
            return result;
        }).when(alerts).acknowledge(RACE_ALERT, CUSTOM);
        try {
            request("committed-revocation-after-real-ack-write", token, "POST", action(RACE_ALERT, "acknowledgement"), 403);
            assertThat(once).isFalse();
            assertState(RACE_ALERT, "OPEN", 0);
            assertThat(jdbc.queryForObject("SELECT acknowledged_by FROM ops_alert_event WHERE id=?", Long.class, RACE_ALERT)).isNull();
            assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, RACE_ALERT)).isNull();
        } finally {
            restorePermission();
            doCallRealMethod().when(alerts).acknowledge(RACE_ALERT, CUSTOM);
        }
        var recovered = request("ack-after-committed-revocation-recovery", token, "POST", action(RACE_ALERT, "acknowledgement"), 200);
        audit(RACE_ALERT, CUSTOM, ROLE, "ALERT_ACKNOWLEDGED", recovered);
    }

    private void revokeAfterClosure(String token) throws Exception {
        LocalDateTime acknowledgedAt = jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, RACE_ALERT);
        AtomicBoolean once = new AtomicBoolean(true);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            if (once.compareAndSet(true, false)) {
                assertState(RACE_ALERT, "CLOSED", 1);
                independentRevocation("closure");
            }
            return result;
        }).when(alerts).close(RACE_ALERT);
        try {
            request("committed-revocation-after-real-close-write", token, "POST", action(RACE_ALERT, "closure"), 403);
            assertThat(once).isFalse();
            assertState(RACE_ALERT, "ACKNOWLEDGED", 1);
            assertThat(jdbc.queryForObject("SELECT closed_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, RACE_ALERT)).isNull();
            assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, RACE_ALERT)).isEqualTo(acknowledgedAt);
        } finally {
            restorePermission();
            doCallRealMethod().when(alerts).close(RACE_ALERT);
        }
        var recovered = request("close-after-committed-revocation-recovery", token, "POST", action(RACE_ALERT, "closure"), 200);
        audit(RACE_ALERT, CUSTOM, ROLE, "ALERT_CLOSED", recovered);
    }

    private void independentRevocation(String phase) throws Exception {
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
        CompletableFuture.runAsync(() -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            try (var connection = pool.getConnection(); var statement = connection.prepareStatement(
                    "UPDATE sys_permission SET permission_code=? WHERE permission_code='alert:manage'")) {
                assertThat(connection.getAutoCommit()).isTrue();
                statement.setQueryTimeout(2);
                statement.setString(1, REVOKED_PERMISSION);
                assertThat(statement.executeUpdate()).isEqualTo(1);
            } catch (java.sql.SQLException exception) {
                throw new IllegalStateException("Synthetic alert permission revocation failed.", exception);
            }
        }).get(5, TimeUnit.SECONDS);
        facts.put(phase + "IndependentRevocationCommitted", true);
    }

    private void revokePermission() {
        assertThat(jdbc.update("UPDATE sys_permission SET permission_code=? WHERE permission_code='alert:manage'", REVOKED_PERMISSION)).isEqualTo(1);
    }
    private void restorePermission() {
        jdbc.update("UPDATE sys_permission SET permission_code='alert:manage' WHERE permission_code=?", REVOKED_PERMISSION);
    }
    private long roleId(String code) {
        return jdbc.queryForObject("SELECT id FROM sys_role WHERE role_code=?", Long.class, code);
    }
    private void warm(long user, String role) {
        var cached = rbac.find(user).orElseThrow();
        assertThat(cached.roles()).contains(role);
        assertThat(cached.permissions()).contains("alert:manage");
    }
    private void fixtures() {
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (?,?,'Synthetic alert role','ACTIVE'),(?,'ZZ_ALERT_SPARE','Synthetic spare role','ACTIVE')",
                CUSTOM_ROLE, ROLE, SPARE_ROLE);
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT ?,id FROM sys_permission WHERE permission_code='alert:manage'", CUSTOM_ROLE);
        for (long id : List.of(ADMIN, CUSTOM, CUSTOMER, COLD, HOLDER)) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic alert authority','ACTIVE')",
                    id, "alert_authority_" + id, encoder.encode(PASSWORD));
            if (id != HOLDER) {
                long role = id == CUSTOM ? CUSTOM_ROLE : roleId(id == CUSTOMER ? "CUSTOMER" : "PLATFORM_ADMIN");
                jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (?,?)", id, role);
            }
        }
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='CUSTOMER'", ADMIN);
        for (long id : List.of(CUSTOM_ALERT, ADMIN_ALERT, RACE_ALERT))
            jdbc.update("INSERT INTO ops_alert_event(id,alert_code,severity,component,summary) VALUES (?,'SYNTHETIC_AUTHORITY','WARNING','MYSQL','Synthetic operational alert')", id);
    }

    private void assertState(long alertId, String expected, int audits) {
        assertThat(jdbc.queryForObject("SELECT status FROM ops_alert_event WHERE id=?", String.class, alertId)).isEqualTo(expected);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='ALERT_EVENT' AND target_id=?", Integer.class,
                Long.toString(alertId))).isEqualTo(audits);
    }
    private void audit(long alertId, long actor, String role, String action, HttpResponse<String> response) {
        var rows = jdbc.queryForList("SELECT actor_user_id,actor_role_code,trace_id,result_code FROM sys_audit_log WHERE target_type='ALERT_EVENT' AND target_id=? AND action_code=?",
                Long.toString(alertId), action);
        assertThat(rows).hasSize(1);
        assertThat(((Number) rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(actor);
        assertThat(rows.getFirst()).containsEntry("actor_role_code", role).containsEntry("result_code", "SUCCESS")
                .containsEntry("trace_id", response.headers().firstValue("X-Trace-Id").orElseThrow());
    }
    private String base() { return "/api/v1/admin/platform/alerts"; }
    private String action(long id, String operation) { return base() + "/" + id + "/" + operation; }
    private String login(long id) throws Exception {
        var body = JSON.writeValueAsString(Map.of("account", "alert_authority_" + id, "password", PASSWORD));
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/login"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case", "login-" + id, "status", response.statusCode()));
        assertThat(response.statusCode()).as("synthetic login status").isEqualTo(200);
        return data(response).path("accessToken").asText();
    }
    private JsonNode data(HttpResponse<String> response) throws Exception { return JSON.readTree(response.body()).path("data"); }
    private HttpResponse<String> request(String name, String token, String method, String path, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(10));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var response = http.send(builder.method(method, HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case", name, "status", response.statusCode()));
        assertThat(response.statusCode()).as(name).isEqualTo(expected);
        assertThat(response.body()).doesNotContain("SQLSTATE", "jdbc:", "password_hash", "SELECT ", "UPDATE ", "INSERT ");
        if (expected >= 400) {
            String code = switch (expected) {
                case 401 -> "ERR-004";
                case 403 -> "ERR-003";
                case 503 -> "ERR-009";
                default -> throw new IllegalArgumentException("Unexpected synthetic error status.");
            };
            JsonNode result = JSON.readTree(response.body());
            assertThat(result.path("code").asText()).isEqualTo(code);
            assertThat(result.path("data").isNull() || result.path("data").isMissingNode()).isTrue();
        }
        if (expected == 200) assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        return response;
    }
    @AfterEach void archiveRequests() throws Exception {
        Path output = Path.of(System.getProperty("smartmall.gate.alert-authority-output", "target/gates/alert-authority.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        try (var stream = Files.newOutputStream(output, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            JSON.writerWithDefaultPrettyPrinter().writeValue(stream, Map.of(
                    "generatedAt", Instant.now().toString(), "completed", completed, "requests", observations, "facts", facts,
                    "scope", "Real local login/JWT, warm Redis RBAC, current MySQL grants, real alert writes and independent committed revocation",
                    "limitations", "Synthetic isolated data; coordinated single-process timing and pool exhaustion, no real DB disconnection, formal provider, UI, multi-instance or system acceptance"));
        }
    }
}
