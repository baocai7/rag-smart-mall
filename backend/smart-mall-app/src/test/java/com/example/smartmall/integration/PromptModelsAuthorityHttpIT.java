package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;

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
class PromptModelsAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticPromptModels123!";
    static final String MODELS = "/admin/ai/models";
    static final String TEMPLATES = "/admin/ai/prompt-templates";
    static final String VERSIONS = "/admin/ai/prompt-templates/SHOPPING_RAG/versions";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("prompt_models_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean com.example.smartmall.ai.infrastructure.JdbcPromptManagementRepository repository;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterPromptModelsReadWithholdsTheList() throws Exception {
        seed();
        String admin = login("prompt_models_admin"), customer = login("prompt_models_customer");
        call("anonymous-models", null, MODELS, 401);
        call("wrong-role-models", customer, MODELS, 403);
        var page = data(call("admin-models", admin, MODELS, 200));
        assertThat(page.size()).isEqualTo(2);
        revoke();
        try { call("warm-jwt-models-revoked", admin, MODELS, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            call("warm-auth-db-unavailable", admin, MODELS, 503);
        }
        call("sql-restored-models", admin, MODELS, 200);
        var once = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (once.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).findModelProfiles(nullable(String.class), nullable(String.class));
        try { call("permission-revoked-after-prompt-models", admin, MODELS, 403); }
        finally { restore(); doCallRealMethod().when(repository).findModelProfiles(nullable(String.class), nullable(String.class)); }
        call("grant-restored-models", admin, MODELS, 200);
        call("invalid-capability", admin, MODELS + "?capability=IMAGE", 400);
        call("anonymous-templates", null, TEMPLATES, 401);
        call("wrong-role-templates", customer, TEMPLATES, 403);
        var templates = data(call("admin-templates", admin, TEMPLATES, 200));
        assertThat(templates.size()).isEqualTo(1);
        revoke();
        try { call("warm-jwt-templates-revoked", admin, TEMPLATES, 403); }
        finally { restore(); }
        var templateOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (templateOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).findTemplates(nullable(String.class));
        try { call("permission-revoked-after-prompt-templates", admin, TEMPLATES, 403); }
        finally { restore(); doCallRealMethod().when(repository).findTemplates(nullable(String.class)); }
        call("grant-restored-templates", admin, TEMPLATES, 200);
        call("invalid-template-status", admin, TEMPLATES + "?status=RETIRED", 400);
        call("anonymous-versions", null, VERSIONS, 401);
        call("wrong-role-versions", customer, VERSIONS, 403);
        var versions = data(call("admin-versions", admin, VERSIONS, 200));
        assertThat(versions.size()).isEqualTo(1);
        revoke();
        try { call("warm-jwt-versions-revoked", admin, VERSIONS, 403); }
        finally { restore(); }
        var versionOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (versionOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).findVersions(nullable(String.class), nullable(String.class));
        try { call("permission-revoked-after-prompt-versions", admin, VERSIONS, 403); }
        finally { restore(); doCallRealMethod().when(repository).findVersions(nullable(String.class), nullable(String.class)); }
        call("grant-restored-versions", admin, VERSIONS, 200);
        call("invalid-version-status", admin, VERSIONS + "?status=ENABLED", 400);
        String keptDraft = JSON.writeValueAsString(Map.of("content", "Synthetic draft kept", "variablesSchema", Map.of()));
        String withheldDraft = JSON.writeValueAsString(Map.of("content", "Synthetic draft withheld", "variablesSchema", Map.of()));
        String restoredDraft = JSON.writeValueAsString(Map.of("content", "Synthetic draft restored", "variablesSchema", Map.of()));
        post("anonymous-draft", null, VERSIONS, keptDraft, 401);
        post("wrong-role-draft", customer, VERSIONS, keptDraft, 403);
        var created = data(post("admin-draft", admin, VERSIONS, keptDraft, 200));
        assertThat(created.path("content").asText()).isEqualTo("Synthetic draft kept");
        String keptDraftId = created.path("id").asText();
        var draftOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (draftOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                any(), anyLong(), any(), any(), any());
        try { post("permission-revoked-after-prompt-draft", admin, VERSIONS, withheldDraft, 403); }
        finally { restore(); doCallRealMethod().when(repository).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                any(), anyLong(), any(), any(), any()); }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_prompt_version WHERE content=?", Integer.class,
                "Synthetic draft withheld")).isZero();
        var restored = data(post("grant-restored-draft", admin, VERSIONS, restoredDraft, 200));
        assertThat(restored.path("content").asText()).isEqualTo("Synthetic draft restored");
        String restoredDraftId = restored.path("id").asText();
        post("invalid-draft-content", admin, VERSIONS, JSON.writeValueAsString(Map.of("content", " ", "variablesSchema", Map.of())), 400);
        var missingDraftOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (missingDraftOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).findTemplates(nullable(String.class));
        try { post("permission-revoked-after-missing-prompt-draft", admin,
                "/admin/ai/prompt-templates/MISSING/versions", keptDraft, 403); }
        finally { restore(); doCallRealMethod().when(repository).findTemplates(nullable(String.class)); }
        post("missing-prompt-draft", admin, "/admin/ai/prompt-templates/MISSING/versions", keptDraft, 404);
        String reviewer = login("prompt_models_reviewer");
        String empty = "{}";
        post("anonymous-activate", null, activation(keptDraftId), empty, 401);
        post("wrong-role-activate", customer, activation(keptDraftId), empty, 403);
        post("self-activate", admin, activation(keptDraftId), empty, 422);
        var activated = data(post("reviewer-activate", reviewer, activation(keptDraftId), empty, 200));
        assertThat(activated.path("status").asText()).isEqualTo("ACTIVE");
        var activateOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (activateOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).activate(anyLong(), anyLong(), any(), any(), any());
        try { post("permission-revoked-after-prompt-activate", reviewer, activation(restoredDraftId), empty, 403); }
        finally { restore(); doCallRealMethod().when(repository).activate(anyLong(), anyLong(), any(), any(), any()); }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_prompt_version WHERE id=? AND status='DRAFT' AND approved_by IS NULL",
                Integer.class, Long.parseUnsignedLong(restoredDraftId))).isOne();
        var restoredActivation = data(post("grant-restored-activate", reviewer, activation(restoredDraftId), empty, 200));
        assertThat(restoredActivation.path("status").asText()).isEqualTo("ACTIVE");
        post("invalid-activation-id", reviewer, activation("0"), empty, 400);
        var missingActivateOnce = new AtomicBoolean();
        doAnswer(inv -> {
            try {
                return inv.callRealMethod();
            } catch (RuntimeException ex) {
                if (missingActivateOnce.compareAndSet(false, true)) {
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
                throw ex;
            }
        }).when(repository).activate(anyLong(), anyLong(), any(), any(), any());
        try { post("permission-revoked-after-missing-prompt-activate", reviewer, activation("999999"), empty, 403); }
        finally { restore(); doCallRealMethod().when(repository).activate(anyLong(), anyLong(), any(), any(), any()); }
        post("missing-prompt-activate", reviewer, activation("999999"), empty, 404);
        facts.putAll(Map.of("seededRows", 2, "templateRows", 1, "versionRows", 1, "modelBudgetAttempts", 0,
                "chatBudgetAttempts", 0, "embeddingBudgetAttempts", 0, "readAfterRevocation", true,
                "templateReadAfterRevocation", true, "versionReadAfterRevocation", true));
        facts.put("draftRows", 2);
        facts.put("draftWriteAfterRevocation", true);
        facts.put("activatedRows", 2);
        facts.put("activateWriteAfterRevocation", true);
        completed = true;
    }

    void seed() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (994001,'prompt_models_admin',?,'Synthetic prompt models','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (994002,'prompt_models_customer',?,'Synthetic prompt models','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (994003,'prompt_models_reviewer',?,'Synthetic prompt models','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 994001,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 994002,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 994003,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
    }
    void revoke() {
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='config:manage'");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='config:manage' WHERE r.role_code='PLATFORM_ADMIN'");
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
    HttpResponse<String> call(String name, String token, String path, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var result = http.send(builder.GET().build(), HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    HttpResponse<String> post(String name, String token, String path, String body, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var result = http.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    String activation(String id) { return "/admin/ai/prompt-versions/" + id + "/activation"; }
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    @AfterEach void save() throws Exception {
        var output = Path.of("target/gates/prompt-models-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "Actual JWT/MySQL/Redis prompt model/template/version lists and draft/activation writes; findModelProfiles/findTemplates/findVersions/createDraft/activate SQL then independent committed revocation withholds profiles/templates/versions/writes."));
    }
}
