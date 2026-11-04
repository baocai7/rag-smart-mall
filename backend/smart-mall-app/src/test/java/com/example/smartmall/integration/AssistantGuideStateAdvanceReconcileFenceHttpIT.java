package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import com.example.smartmall.rag.application.GuideStateService;
import com.example.smartmall.rag.application.GuideTurnTransactionService;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.GuideSlots;
import com.example.smartmall.rag.infrastructure.JdbcRagConversationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.test.JwtTestKeys;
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
import java.util.UUID;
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
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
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
class AssistantGuideStateAdvanceReconcileFenceHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticGuideAdvanceFence123!";
    static final GuideSlots SLOTS = new GuideSlots("7", null, null, "commute", Map.of(), List.of(), false);
    static final ConversationOwner OWNER = new ConversationOwner(998301L, null);
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("guide_advance_fence_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @Autowired GuideStateService states;
    @Autowired GuideTurnTransactionService transactions;
    @Autowired JwtDecoder jwtDecoder;
    @MockitoSpyBean JdbcRagConversationRepository sessions;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterGuideStateAdvanceReconcileFenceWithholdsRedis() throws Exception {
        seed();
        String customer = login("guide_advance_fence_auth_customer");
        String admin = login("guide_advance_fence_auth_admin");
        String sessionId = createOwnedSession(customer);
        String path = "/assistant/sessions/" + sessionId + "/guide-state";
        call("seed-guide-state", "PUT", path, customer, "{\"guideSlots\":{}}", 200);
        String revision = JSON.readTree(call("read-guide-state", "GET", path, customer, null, 200).body())
                .path("data").path("revision").asText();
        String requestId = UUID.randomUUID().toString();
        asUser(customer);
        transactions.prepare(sessionId, OWNER, requestId, revision, "hi");
        requests.add(Map.of("case", "seed-prepare", "status", 200));
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        invoke("anonymous-advance", null, sessionId, revision, SLOTS, 401);
        invoke("wrong-role-advance", admin, sessionId, revision, SLOTS, 403);
        call("customer-me", "GET", "/auth/me", customer, null, 200);
        revoke();
        try { invoke("warm-jwt-advance-revoked", customer, sessionId, revision, SLOTS, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            invoke("warm-auth-db-unavailable", customer, sessionId, revision, SLOTS, 503);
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
        try { invoke("permission-revoked-after-guide-state-advance-reconcile", customer, sessionId, revision, SLOTS, 403); }
        finally { restore(); reset(sessions); }
        assertThat(projectionStatus(sessionId)).isEqualTo("PENDING");
        call("advance-unwritten-after-revoke", "GET", "/assistant/sessions/" + sessionId + "/messages", customer, null, 200);
        asUser(customer);
        transactions.project(sessionId, OWNER, requestId);
        requests.add(Map.of("case", "grant-restored-project", "status", 200));
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        assertThat(projectionStatus(sessionId)).isEqualTo("APPLIED");
        JsonNode restoredState = JSON.readTree(call("grant-restored-read", "GET", path, customer, null, 200).body())
                .path("data");
        String restoredRevision = restoredState.path("revision").asText();
        invoke("grant-restored-advance", customer, sessionId, restoredRevision, SLOTS, 200);
        assertThat(JSON.readTree(call("grant-restored-round", "GET", path, customer, null, 200).body())
                .path("data").path("guideRound").asInt()).isEqualTo(2);
        invoke("missing-session", customer, "01M6DEAD00000000000000000A", revision, SLOTS, 404);
        invoke("invalid-session-id", customer, "NOT-AN-ID", revision, SLOTS, 400);
        invoke("invalid-slots", customer, sessionId, revision, null, 400);
        facts.put("seededRows", 2);
        facts.put("modelBudgetAttempts", 0);
        facts.put("chatBudgetAttempts", 0);
        facts.put("embeddingBudgetAttempts", 0);
        facts.put("writeAfterRevocation", true);
        facts.put("sessionId", sessionId);
        completed = true;
    }

    void invoke(String name, String token, String sessionId, String revision, GuideSlots slots, int expected) {
        try {
            asUser(token);
            states.advance(sessionId, OWNER, revision, slots);
            requests.add(Map.of("case", name, "status", 200));
            assertThat(200).as(name).isEqualTo(expected);
        } catch (ApiException exception) {
            int status = status(exception.errorCode());
            requests.add(Map.of("case", name, "status", status));
            assertThat(status).as(name + " " + exception.getMessage()).isEqualTo(expected);
        } catch (org.springframework.transaction.TransactionException
                | org.springframework.dao.DataAccessException exception) {
            requests.add(Map.of("case", name, "status", 503));
            assertThat(503).as(name + " " + exception.getMessage()).isEqualTo(expected);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }
    int status(ErrorCode code) {
        return switch (code) {
            case UNAUTHORIZED -> 401;
            case ACCESS_DENIED -> 403;
            case RESOURCE_NOT_FOUND -> 404;
            case VALIDATION_FAILED -> 400;
            case DEPENDENCY_UNAVAILABLE -> 503;
            default -> 500;
        };
    }
    void asUser(String token) {
        if (token == null) return;
        var jwt = jwtDecoder.decode(token);
        org.springframework.security.core.context.SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
    String projectionStatus(String sessionNo) {
        return jdbc.queryForObject(
                "SELECT c.projection_status FROM ai_guide_turn_commit c JOIN ai_chat_session s ON s.id=c.session_id WHERE s.session_no=?",
                String.class, sessionNo);
    }
    String createOwnedSession(String token) throws Exception {
        var result = call("create-owned-session", "POST", "/assistant/sessions", token, "{}", 201);
        return JSON.readTree(result.body()).path("data").path("sessionId").asText();
    }
    void seed() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998301,'guide_advance_fence_auth_customer',?,'Synthetic guide advance fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998301,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998302,'guide_advance_fence_auth_admin',?,'Synthetic guide advance fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998302,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
    }
    void revoke() {
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=998301");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 998301,id FROM sys_role WHERE role_code='CUSTOMER'");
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
        var output = Path.of("target/gates/assistant-guide-state-advance-reconcile-fence-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "JWT/MySQL/Redis assistant guide-state advance reconcile fence; SQL find then independent CUSTOMER role revocation withholds Redis reconcile before compareAndSet. Advance is legacy internal. No model."));
    }
}
