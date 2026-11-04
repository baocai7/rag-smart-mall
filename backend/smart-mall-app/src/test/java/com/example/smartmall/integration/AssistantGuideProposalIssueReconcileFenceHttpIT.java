package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import com.example.smartmall.rag.application.GuideProposalTransactionService;
import com.example.smartmall.rag.application.GuideSlotMappingService;
import com.example.smartmall.rag.application.GuideTurnTransactionService;
import com.example.smartmall.rag.domain.GuideSlots;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.infrastructure.JdbcRagConversationRepository;
import com.example.smartmall.test.JwtTestKeys;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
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
        "smart-mall.search.product-cleanup.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=http://127.0.0.1:1", "smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.model-name=synthetic-embedding", "smart-mall.embedding.dimensions=2",
        "spring.elasticsearch.uris=http://127.0.0.1:1",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class AssistantGuideProposalIssueReconcileFenceHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticGuideIssueFence123!";
    static final ConversationOwner OWNER = new ConversationOwner(998261L, null);
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("guide_issue_fence_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @Autowired StringRedisTemplate redis;
    @Autowired GuideTurnTransactionService transactions;
    @Autowired GuideProposalTransactionService proposals;
    @Autowired JwtDecoder jwtDecoder;
    @MockitoSpyBean JdbcRagConversationRepository sessions;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterGuideProposalIssueReconcileFenceWithholdsRedis() throws Exception {
        seed();
        String customer = login("guide_issue_fence_auth_customer");
        String admin = login("guide_issue_fence_auth_admin");
        String sessionId = createOwnedSession(customer);
        String statePath = "/assistant/sessions/" + sessionId + "/guide-state";
        String path = "/assistant/sessions/" + sessionId + "/guide-proposals";
        call("seed-guide-state", "PUT", statePath, customer, "{\"guideSlots\":{}}", 200);
        JsonNode state = JSON.readTree(call("read-guide-state", "GET", statePath, customer, null, 200).body()).path("data");
        String revision = state.path("revision").asText();
        String requestId = UUID.randomUUID().toString();
        asUser(customer);
        transactions.prepare(sessionId, OWNER, requestId, revision, "hi");
        requests.add(Map.of("case", "seed-prepare", "status", 200));
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        String body = JSON.writeValueAsString(Map.of(
                "message", "仅看有货", "updateMode", "MERGE", "expectedRevision", revision));
        call("anonymous-issue", "POST", path, null, body, 401);
        call("wrong-role-issue", "POST", path, admin, body, 404);
        call("customer-me", "GET", "/auth/me", customer, null, 200);
        revoke();
        try { call("warm-jwt-issue-revoked", "POST", path, customer, body, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            call("warm-auth-db-unavailable", "POST", path, customer, body, 503);
        }
        call("sql-restored-me", "GET", "/auth/me", customer, null, 200);
        var once = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (once.compareAndSet(false, true)) {
                try {
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            }
            return result;
        }).when(sessions).findOwnedActiveSessionForUpdate(anyString(), any(), any());
        try { invokeIssue("permission-revoked-after-guide-proposal-issue-reconcile", customer, sessionId, revision, 403); }
        finally { restore(); reset(sessions); }
        assertThat(projectionStatus(sessionId)).isEqualTo("PENDING");
        call("issue-unwritten-after-revoke", "GET", "/assistant/sessions/" + sessionId + "/messages", customer, null, 200);
        assertThat(proposalKeys(sessionId)).isEmpty();
        asUser(customer);
        transactions.project(sessionId, OWNER, requestId);
        requests.add(Map.of("case", "grant-restored-project", "status", 200));
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        assertThat(projectionStatus(sessionId)).isEqualTo("APPLIED");
        String restoredRevision = JSON.readTree(call("grant-restored-read", "GET", statePath, customer, null, 200).body())
                .path("data").path("revision").asText();
        String restoredBody = JSON.writeValueAsString(Map.of(
                "message", "仅看有货", "updateMode", "MERGE", "expectedRevision", restoredRevision));
        invokeIssue("grant-restored-issue", customer, sessionId, restoredRevision, 200);
        assertThat(proposalKeys(sessionId)).isNotEmpty();
        call("missing-session", "POST", "/assistant/sessions/01M6DEAD000000000000000009/guide-proposals", customer, body, 404);
        call("invalid-session-id", "POST", "/assistant/sessions/NOT-AN-ID/guide-proposals", customer, body, 400);
        call("invalid-revision", "POST", path, customer, JSON.writeValueAsString(Map.of(
                "message", "仅看有货", "updateMode", "MERGE", "expectedRevision", "not-a-revision")), 400);
        facts.put("seededRows", 2);
        facts.put("modelBudgetAttempts", 0);
        facts.put("chatBudgetAttempts", 0);
        facts.put("embeddingBudgetAttempts", 0);
        facts.put("writeAfterRevocation", true);
        facts.put("sessionId", sessionId);
        completed = true;
    }

    static final GuideSlotMappingService.Result MAPPED = new GuideSlotMappingService.Result(
            "REVIEW_REQUIRED", null, new GuideSlots(null, null, null, null, Map.of(), List.of(), true),
            true, null, null, "EXPLICIT_SLOT_EDIT");
    void invokeIssue(String name, String token, String sessionId, String revision, int expected) {
        if (token != null) asUser(token);
        else org.springframework.security.core.context.SecurityContextHolder.clearContext();
        try {
            proposals.issue(sessionId, OWNER, revision, MAPPED);
            requests.add(Map.of("case", name, "status", 200));
            assertThat(200).as(name).isEqualTo(expected);
        } catch (ApiException exception) {
            int status = switch (exception.errorCode()) {
                case UNAUTHORIZED -> 401;
                case ACCESS_DENIED -> 403;
                case RESOURCE_NOT_FOUND -> 404;
                case VALIDATION_FAILED -> 400;
                case DEPENDENCY_UNAVAILABLE -> 503;
                default -> 500;
            };
            requests.add(Map.of("case", name, "status", status));
            assertThat(status).as(name + " " + exception.getMessage()).isEqualTo(expected);
        } catch (org.springframework.transaction.TransactionException exception) {
            requests.add(Map.of("case", name, "status", 503));
            assertThat(503).as(name).isEqualTo(expected);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }
    void asUser(String token) {
        var jwt = jwtDecoder.decode(token);
        org.springframework.security.core.context.SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
    String projectionStatus(String sessionNo) {
        return jdbc.queryForObject(
                "SELECT c.projection_status FROM ai_guide_turn_commit c JOIN ai_chat_session s ON s.id=c.session_id WHERE s.session_no=?",
                String.class, sessionNo);
    }
    java.util.Set<String> proposalKeys(String sessionNo) {
        Long id = jdbc.queryForObject("SELECT id FROM ai_chat_session WHERE session_no=?", Long.class, sessionNo);
        var keys = redis.keys("smart-mall:rag:guide-proposal:v1:" + id + ":*");
        return keys == null ? java.util.Set.of() : keys;
    }
    String createOwnedSession(String token) throws Exception {
        var result = call("create-owned-session", "POST", "/assistant/sessions", token, "{}", 201);
        return JSON.readTree(result.body()).path("data").path("sessionId").asText();
    }
    void seed() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998261,'guide_issue_fence_auth_customer',?,'Synthetic guide issue fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998261,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998262,'guide_issue_fence_auth_admin',?,'Synthetic guide issue fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998262,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
    }
    void revoke() {
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=998261");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 998261,id FROM sys_role WHERE role_code='CUSTOMER'");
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
    HttpResponse<String> call(String name, String method, String path, String token, String body, int expected)
            throws Exception {
        var publisher = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).method(method, publisher);
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.header("Content-Type", "application/json");
        builder.header("Origin", "http://localhost:5173");
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200 || expected == 201) {
            assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        }
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    @AfterEach void save() throws Exception {
        var output = Path.of("target/gates/assistant-guide-proposal-issue-reconcile-fence-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "JWT/MySQL/Redis assistant guide-proposal issue reconcile fence; SQL find then independent CUSTOMER role revocation withholds Redis reconcile before proposal issue. Restored MERGE 仅看有货, no model."));
    }
}
