package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=2", "spring.datasource.hikari.connection-timeout=500",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        "smart-mall.search.product-cleanup.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false", "smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.infrastructure.minio.access-key=synthetic", "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=",
        "smart-mall.embedding.api-key=", "spring.elasticsearch.uris=http://127.0.0.1:1",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class AuditLogAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticAudit123!";
    static final String BASE = "/admin/platform/audit-logs";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("audit_log_authority_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(n -> false).withExposedPorts(6379);
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", MYSQL::getJdbcUrl);
        r.add("spring.datasource.username", MYSQL::getUsername);
        r.add("spring.datasource.password", MYSQL::getPassword);
        r.add("spring.data.redis.host", REDIS::getHost);
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        r.add("spring.data.redis.password", () -> "");
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired javax.sql.DataSource dataSource;
    @MockitoSpyBean com.example.smartmall.admin.infrastructure.JdbcAuditLogRepository repository;
    @MockitoSpyBean com.example.smartmall.file.application.FileObjectStorageService files;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterAuditReadWithholdsThePage() throws Exception {
        seed();
        String admin = login("audit_admin"), customer = login("audit_customer"),
                reviewer = login("audit_reviewer");
        call("anonymous-list", null, "", 401);
        call("wrong-role-list", customer, "", 403);
        var page = data(call("admin-list", admin, "?actionCode=TEST_AUDIT_AUTH", 200));
        assertThat(page.path("items").size()).isEqualTo(2);
        revoke();
        try { call("warm-jwt-list-revoked", admin, "?actionCode=TEST_AUDIT_AUTH", 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            call("warm-auth-db-unavailable", admin, "?actionCode=TEST_AUDIT_AUTH", 503);
        }
        call("sql-restored-list", admin, "?actionCode=TEST_AUDIT_AUTH", 200);
        var once = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (once.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).find(any());
        try { call("permission-revoked-after-audit-log-list", admin, "?actionCode=TEST_AUDIT_AUTH", 403); }
        finally { restore(); doCallRealMethod().when(repository).find(any()); }
        call("grant-restored-list", admin, "?actionCode=TEST_AUDIT_AUTH", 200);
        call("invalid-result", admin, "?resultCode=UNKNOWN", 400);
        call("anonymous-export-request", null, "/export-requests/996200", 401);
        call("wrong-role-export-request", customer, "/export-requests/996200", 403);
        var detail = data(call("admin-export-request", admin, "/export-requests/996200", 200));
        assertThat(detail.path("status").asText()).isEqualTo("PENDING");
        var exportOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (exportOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).findExportRequest(anyLong());
        try { call("permission-revoked-after-audit-export-request", admin, "/export-requests/996200", 403); }
        finally { restore(); }
        var missingOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (missingOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).findExportRequest(anyLong());
        try { call("permission-revoked-after-missing-audit-export-request", admin, "/export-requests/996299", 403); }
        finally { restore(); doCallRealMethod().when(repository).findExportRequest(anyLong()); }
        call("grant-restored-export-request", admin, "/export-requests/996200", 200);
        call("invalid-export-request-id", admin, "/export-requests/bad", 400);
        String exportBody = JSON.writeValueAsString(Map.of(
                "reason", "Quarterly security review evidence collection",
                "confirmationText", "EXPORT AUDIT LOGS"));
        post("anonymous-export-post", null, "/export-requests", exportBody, 401);
        post("wrong-role-export-post", customer, "/export-requests", exportBody, 403);
        var created = data(post("admin-export-post", admin, "/export-requests", exportBody, 202));
        assertThat(created.path("status").asText()).isEqualTo("PENDING");
        var appendOnce = new AtomicBoolean();
        doAnswer(inv -> {
            inv.callRealMethod();
            if (appendOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return null;
        }).when(repository).appendExportRequest(anyLong(), anyLong(), any(), any(), any(), any());
        try { post("permission-revoked-after-audit-export-append", admin, "/export-requests", exportBody, 403); }
        finally { restore(); doCallRealMethod().when(repository).appendExportRequest(anyLong(), anyLong(), any(), any(), any(), any()); }
        post("grant-restored-export-post", admin, "/export-requests", exportBody, 202);
        post("invalid-export-reason", admin, "/export-requests",
                JSON.writeValueAsString(Map.of("reason", "too short", "confirmationText", "EXPORT AUDIT LOGS")), 400);
        String decisionBody = JSON.writeValueAsString(Map.of(
                "approve", true, "reason", "Reviewed for incident investigation"));
        patch("anonymous-export-decision", null, "/export-requests/996200/decision", decisionBody, 401);
        patch("wrong-role-export-decision", customer, "/export-requests/996200/decision", decisionBody, 403);
        patch("self-approve-export-decision", admin, "/export-requests/996200/decision", decisionBody, 422);
        var decided = data(patch("reviewer-export-decision", reviewer, "/export-requests/996200/decision",
                decisionBody, 200));
        assertThat(decided.path("status").asText()).isEqualTo("APPROVED");
        var decideOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (decideOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revokeExport).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).decideExport(anyLong(), anyLong(), anyLong(), anyBoolean(), any(), any());
        try { patch("permission-revoked-after-audit-export-decision", reviewer,
                "/export-requests/996201/decision", decisionBody, 403); }
        finally { restoreExport(); doCallRealMethod().when(repository)
                .decideExport(anyLong(), anyLong(), anyLong(), anyBoolean(), any(), any()); }
        patch("grant-restored-export-decision", reviewer, "/export-requests/996201/decision", decisionBody, 200);
        patch("invalid-export-decision-reason", reviewer, "/export-requests/996201/decision",
                JSON.writeValueAsString(Map.of("approve", true, "reason", "no")), 400);
        doAnswer(inv -> new ByteArrayInputStream("id,trace_id\n".getBytes(StandardCharsets.UTF_8)))
                .when(files).get(any());
        call("anonymous-export-download", null, "/export-requests/996210/download", 401);
        call("wrong-role-export-download", customer, "/export-requests/996210/download", 403);
        call("reviewer-export-download", reviewer, "/export-requests/996210/download", 200);
        var downloadOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (downloadOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revokeExport).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).markDownloaded(anyLong(), anyLong(), any());
        try { call("permission-revoked-after-audit-export-download", reviewer,
                "/export-requests/996211/download", 403); }
        finally { restoreExport(); doCallRealMethod().when(repository)
                .markDownloaded(anyLong(), anyLong(), any()); }
        call("grant-restored-export-download", reviewer, "/export-requests/996211/download", 200);
        call("invalid-export-download-id", reviewer, "/export-requests/bad/download", 400);
        facts.putAll(Map.of("seededRows", 2, "seededExportJobs", 2, "modelBudgetAttempts", 0,
                "readAfterRevocation", true, "exportReadAfterRevocation", true, "exportWriteAfterRevocation", true,
                "exportDecisionAfterRevocation", true, "seededReviewers", 1));
        facts.put("seededDownloadJobs", 2);
        facts.put("exportDownloadAfterRevocation", true);
        completed = true;
    }

    void seed() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (996001,'audit_admin',?,'Synthetic audit','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (996002,'audit_customer',?,'Synthetic audit','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (996003,'audit_reviewer',?,'Synthetic audit','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 996001,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 996002,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 996003,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,created_at)
                VALUES (996100,'01AUDITLOG0000000000000001',996001,'PLATFORM_ADMIN','TEST_AUDIT_AUTH','USER','996001','SUCCESS','2026-10-20 12:00:00.000')
                """);
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,created_at)
                VALUES (996101,'01AUDITLOG0000000000000002',996001,'PLATFORM_ADMIN','TEST_AUDIT_AUTH','USER','996002','SUCCESS','2026-10-20 13:00:00.000')
                """);
        jdbc.update("""
                INSERT INTO ops_maintenance_job(id,job_no,job_type,scope_json,status,progress_percent,requested_by,confirmation_hash)
                VALUES (996200,'AUD-EXP-996200','AUDIT_EXPORT','{}','PENDING',0,996001,UNHEX(REPEAT('aa',32)))
                """);
        jdbc.update("""
                INSERT INTO ops_maintenance_job(id,job_no,job_type,scope_json,status,progress_percent,requested_by,confirmation_hash)
                VALUES (996201,'AUD-EXP-996201','AUDIT_EXPORT','{}','PENDING',0,996001,UNHEX(REPEAT('aa',32)))
                """);
        jdbc.update("""
                INSERT INTO sys_file_object(id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type,status,created_by)
                VALUES (996310,'audit-export-it','audit-export/996210.csv','export.csv','text/csv',12,UNHEX(REPEAT('ab',32)),'EXPORT','ACTIVE',996001)
                """);
        jdbc.update("""
                INSERT INTO sys_file_object(id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type,status,created_by)
                VALUES (996311,'audit-export-it','audit-export/996211.csv','export.csv','text/csv',12,UNHEX(REPEAT('cd',32)),'EXPORT','ACTIVE',996001)
                """);
        jdbc.update("""
                INSERT INTO ops_maintenance_job(id,job_no,job_type,scope_json,status,progress_percent,requested_by,confirmation_hash,result_file_id,result_expires_at)
                VALUES (996210,'AUD-EXP-996210','AUDIT_EXPORT','{}','SUCCEEDED',100,996001,UNHEX(REPEAT('aa',32)),996310,DATE_ADD(CURRENT_TIMESTAMP(3), INTERVAL 1 DAY))
                """);
        jdbc.update("""
                INSERT INTO ops_maintenance_job(id,job_no,job_type,scope_json,status,progress_percent,requested_by,confirmation_hash,result_file_id,result_expires_at)
                VALUES (996211,'AUD-EXP-996211','AUDIT_EXPORT','{}','SUCCEEDED',100,996001,UNHEX(REPEAT('aa',32)),996311,DATE_ADD(CURRENT_TIMESTAMP(3), INTERVAL 1 DAY))
                """);
    }
    void revoke() {
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='audit:read'");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='audit:read' WHERE r.role_code='PLATFORM_ADMIN'");
    }
    void revokeExport() {
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='audit:export'");
    }
    void restoreExport() {
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='audit:export' WHERE r.role_code='PLATFORM_ADMIN'");
    }
    String login(String account) throws Exception {
        var request = HttpRequest.newBuilder(uri("/auth/login")).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account", account, "password", PASSWORD))))
                .build();
        var result = http.send(request, HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", "login-" + account, "status", result.statusCode()));
        assertThat(result.statusCode()).isEqualTo(200);
        return JSON.readTree(result.body()).path("data").path("accessToken").asText();
    }
    JsonNode data(HttpResponse<String> response) throws Exception { return JSON.readTree(response.body()).path("data"); }
    HttpResponse<String> call(String name, String token, String query, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(BASE + query)).timeout(Duration.ofSeconds(20));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var result = http.send(builder.GET().build(), HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200 || expected == 202) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    HttpResponse<String> post(String name, String token, String path, String body, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(BASE + path)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var result = http.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200 || expected == 202) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    HttpResponse<String> patch(String name, String token, String path, String body, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(BASE + path)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var result = http.send(builder.method("PATCH", HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200 || expected == 202) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    @AfterEach void save() throws Exception {
        var output = Path.of("target/gates/audit-log-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "Actual JWT/MySQL/Redis audit log list/export-request/decision/download; find/findExportRequest/appendExportRequest/decideExport/markDownloaded SQL then independent committed revocation withholds page/detail/write/decision/download."));
    }
}
