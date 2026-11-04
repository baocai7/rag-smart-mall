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
class FaqListAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticFaqList123!";
    static final String BASE = "/admin/cs/faqs";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("faq_list_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean com.example.smartmall.faq.infrastructure.JdbcFaqRepository repository;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterFaqListReadWithholdsThePage() throws Exception {
        seed();
        String agent = login("faq_list_agent"), customer = login("faq_list_customer");
        call("anonymous-list", null, "", 401);
        call("wrong-role-list", customer, "", 403);
        var page = data(call("agent-list", agent, "", 200));
        assertThat(page.path("total").asInt()).isEqualTo(1);
        assertThat(page.path("items").size()).isEqualTo(1);
        revoke();
        try { call("warm-jwt-list-revoked", agent, "", 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            call("warm-auth-db-unavailable", agent, "", 503);
        }
        call("sql-restored-list", agent, "", 200);
        var once = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (once.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).findPage(any(), any(), anyInt(), anyInt());
        try { call("permission-revoked-after-faq-list", agent, "", 403); }
        finally { restore(); doCallRealMethod().when(repository).findPage(any(), any(), anyInt(), anyInt()); }
        call("grant-restored-list", agent, "", 200);
        call("invalid-status", agent, "?status=DELETED", 400);
        call("anonymous-detail", null, "/998100", 401);
        call("wrong-role-detail", customer, "/998100", 403);
        var detail = data(call("agent-detail", agent, "/998100", 200));
        assertThat(detail.path("faq").path("id").asText()).isEqualTo("998100");
        call("missing-detail", agent, "/998199", 404);
        var detailOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (detailOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).findDetail(anyLong());
        try { call("permission-revoked-after-faq-detail", agent, "/998100", 403); }
        finally { restore(); doCallRealMethod().when(repository).findDetail(anyLong()); }
        call("grant-restored-detail", agent, "/998100", 200);
        var missingOnce = new AtomicBoolean();
        doAnswer(inv -> {
            try {
                return inv.callRealMethod();
            } finally {
                if (missingOnce.compareAndSet(false, true)) {
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        }).when(repository).findDetail(anyLong());
        try { call("permission-revoked-after-missing-faq-detail", agent, "/998199", 403); }
        finally { restore(); doCallRealMethod().when(repository).findDetail(anyLong()); }
        call("invalid-faq-id", agent, "/0", 400);
        String createBody = JSON.writeValueAsString(Map.of(
                "title", "Synthetic create kept",
                "question", "How do I create a FAQ?",
                "answer", "Use the FAQ create endpoint."));
        String withheldBody = JSON.writeValueAsString(Map.of(
                "title", "Synthetic create withheld",
                "question", "Should a revoked write keep the FAQ?",
                "answer", "No, the create must roll back."));
        String restoredBody = JSON.writeValueAsString(Map.of(
                "title", "Synthetic create restored",
                "question", "Can create succeed after grant restore?",
                "answer", "Yes, the create is allowed again."));
        String missingProductBody = JSON.writeValueAsString(Map.of(
                "productId", "998199",
                "title", "Synthetic missing product",
                "question", "What if the product is missing?",
                "answer", "Return not found after current permission."));
        post("anonymous-create", null, "", createBody, 401);
        post("wrong-role-create", customer, "", createBody, 403);
        var created = data(post("agent-create", agent, "", createBody, 201));
        assertThat(created.path("faq").path("title").asText()).isEqualTo("Synthetic create kept");
        var createOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (createOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
        try { post("permission-revoked-after-faq-create", agent, "", withheldBody, 403); }
        finally { restore(); doCallRealMethod().when(repository).create(anyLong(), any(), nullable(Long.class),
                any(), anyLong(), any(), any(), nullable(LocalDateTime.class), nullable(LocalDateTime.class),
                anyLong(), any(), any(), any()); }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_faq WHERE title=?", Integer.class,
                "Synthetic create withheld")).isZero();
        var restored = data(post("grant-restored-create", agent, "", restoredBody, 201));
        assertThat(restored.path("faq").path("title").asText()).isEqualTo("Synthetic create restored");
        post("invalid-create-title", agent, "", JSON.writeValueAsString(Map.of(
                "title", " ", "question", "How?", "answer", "No.")), 400);
        var missingProductOnce = new AtomicBoolean();
        doAnswer(inv -> {
            try {
                return inv.callRealMethod();
            } finally {
                if (missingProductOnce.compareAndSet(false, true)) {
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        }).when(repository).productExists(anyLong());
        try { post("permission-revoked-after-missing-create-product", agent, "", missingProductBody, 403); }
        finally { restore(); doCallRealMethod().when(repository).productExists(anyLong()); }
        post("missing-create-product", agent, "", missingProductBody, 404);
        String draftBody = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 0,
                "question", "Synthetic draft kept",
                "answer", "Keep this draft version."));
        String withheldDraft = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 1,
                "question", "Synthetic draft withheld",
                "answer", "This draft must roll back."));
        String restoredDraft = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 1,
                "question", "Synthetic draft restored",
                "answer", "Draft is allowed again."));
        String missingDraft = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 0,
                "question", "Synthetic missing FAQ draft",
                "answer", "Return not found after current permission."));
        post("anonymous-draft", null, "/998100/versions", draftBody, 401);
        post("wrong-role-draft", customer, "/998100/versions", draftBody, 403);
        var drafted = data(post("agent-draft", agent, "/998100/versions", draftBody, 200));
        assertThat(drafted.path("faq").path("version").asInt()).isEqualTo(1);
        String keptDraftId = drafted.path("versions").get(0).path("id").asText();
        var draftOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (draftOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
        try { post("permission-revoked-after-faq-draft", agent, "/998100/versions", withheldDraft, 403); }
        finally { restore(); doCallRealMethod().when(repository).createDraftVersion(anyLong(), anyInt(),
                anyLong(), any(), any(), nullable(LocalDateTime.class), nullable(LocalDateTime.class),
                anyLong(), any(), any(), any()); }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_faq_version WHERE question=?", Integer.class,
                "Synthetic draft withheld")).isZero();
        var restoredDrafted = data(post("grant-restored-draft", agent, "/998100/versions", restoredDraft, 200));
        assertThat(restoredDrafted.path("faq").path("version").asInt()).isEqualTo(2);
        post("invalid-draft-faq-id", agent, "/0/versions", draftBody, 400);
        var missingDraftOnce = new AtomicBoolean();
        doAnswer(inv -> {
            try {
                return inv.callRealMethod();
            } finally {
                if (missingDraftOnce.compareAndSet(false, true)) {
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        }).when(repository).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
        try { post("permission-revoked-after-missing-faq-draft", agent, "/998199/versions", missingDraft, 403); }
        finally { restore(); doCallRealMethod().when(repository).createDraftVersion(anyLong(), anyInt(),
                anyLong(), any(), any(), nullable(LocalDateTime.class), nullable(LocalDateTime.class),
                anyLong(), any(), any(), any()); }
        post("missing-faq-draft", agent, "/998199/versions", missingDraft, 404);
        String updatePath = "/998100/versions/" + keptDraftId;
        String updateBody = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 2,
                "question", "Synthetic update kept",
                "answer", "Keep this draft update."));
        String withheldUpdate = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 3,
                "question", "Synthetic update withheld",
                "answer", "This draft update must roll back."));
        String restoredUpdate = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 3,
                "question", "Synthetic update restored",
                "answer", "Draft update is allowed again."));
        String missingUpdate = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 0,
                "question", "Synthetic missing FAQ update",
                "answer", "Return not found after current permission."));
        put("anonymous-update-draft", null, updatePath, updateBody, 401);
        put("wrong-role-update-draft", customer, updatePath, updateBody, 403);
        var updated = data(put("agent-update-draft", agent, updatePath, updateBody, 200));
        assertThat(updated.path("faq").path("version").asInt()).isEqualTo(3);
        var updateOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (updateOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
        try { put("permission-revoked-after-faq-update-draft", agent, updatePath, withheldUpdate, 403); }
        finally { restore(); doCallRealMethod().when(repository).updateDraft(anyLong(), anyLong(), anyInt(),
                any(), any(), nullable(LocalDateTime.class), nullable(LocalDateTime.class),
                anyLong(), any(), any(), any()); }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_faq_version WHERE question=?", Integer.class,
                "Synthetic update withheld")).isZero();
        var restoredUpdated = data(put("grant-restored-update-draft", agent, updatePath, restoredUpdate, 200));
        assertThat(restoredUpdated.path("faq").path("version").asInt()).isEqualTo(4);
        put("invalid-update-draft-id", agent, "/0/versions/1", updateBody, 400);
        var missingUpdateOnce = new AtomicBoolean();
        doAnswer(inv -> {
            try {
                return inv.callRealMethod();
            } finally {
                if (missingUpdateOnce.compareAndSet(false, true)) {
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        }).when(repository).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
        try { put("permission-revoked-after-missing-faq-update-draft", agent,
                "/998199/versions/998199", missingUpdate, 403); }
        finally { restore(); doCallRealMethod().when(repository).updateDraft(anyLong(), anyLong(), anyInt(),
                any(), any(), nullable(LocalDateTime.class), nullable(LocalDateTime.class),
                anyLong(), any(), any(), any()); }
        put("missing-faq-update-draft", agent, "/998199/versions/998199", missingUpdate, 404);
        Long otherDraftId = jdbc.queryForObject(
                "SELECT id FROM ai_faq_version WHERE faq_id=998100 AND id<>? AND status='DRAFT'",
                Long.class, Long.parseUnsignedLong(keptDraftId));
        String submitPath = "/998100/versions/" + otherDraftId + "/submit";
        String keptSubmitPath = "/998100/versions/" + keptDraftId + "/submit";
        String submitBody = JSON.writeValueAsString(Map.of("expectedFaqVersion", 4));
        String withheldSubmit = JSON.writeValueAsString(Map.of("expectedFaqVersion", 5));
        String restoredSubmit = JSON.writeValueAsString(Map.of("expectedFaqVersion", 5));
        String missingSubmit = JSON.writeValueAsString(Map.of("expectedFaqVersion", 0));
        post("anonymous-submit", null, submitPath, submitBody, 401);
        post("wrong-role-submit", customer, submitPath, submitBody, 403);
        var submitted = data(post("agent-submit", agent, submitPath, submitBody, 200));
        assertThat(submitted.path("faq").path("version").asInt()).isEqualTo(5);
        assertThat(submitted.path("versions").findValuesAsText("status")).contains("PENDING_REVIEW");
        var submitOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (submitOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
        try { post("permission-revoked-after-faq-submit", agent, keptSubmitPath, withheldSubmit, 403); }
        finally { restore(); doCallRealMethod().when(repository)
                .submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()); }
        assertThat(jdbc.queryForObject("SELECT status FROM ai_faq_version WHERE id=?", String.class,
                Long.parseUnsignedLong(keptDraftId))).isEqualTo("DRAFT");
        var restoredSubmitted = data(post("grant-restored-submit", agent, keptSubmitPath, restoredSubmit, 200));
        assertThat(restoredSubmitted.path("faq").path("version").asInt()).isEqualTo(6);
        post("invalid-submit-id", agent, "/0/versions/1/submit", submitBody, 400);
        var missingSubmitOnce = new AtomicBoolean();
        doAnswer(inv -> {
            try {
                return inv.callRealMethod();
            } finally {
                if (missingSubmitOnce.compareAndSet(false, true)) {
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        }).when(repository).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
        try { post("permission-revoked-after-missing-faq-submit", agent,
                "/998199/versions/998199/submit", missingSubmit, 403); }
        finally { restore(); doCallRealMethod().when(repository)
                .submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()); }
        post("missing-faq-submit", agent, "/998199/versions/998199/submit", missingSubmit, 404);
        String reviewer = login("faq_list_reviewer");
        String approvePath = "/998100/versions/" + otherDraftId + "/approve";
        String keptApprovePath = "/998100/versions/" + keptDraftId + "/approve";
        String approveBody = JSON.writeValueAsString(Map.of("expectedFaqVersion", 6));
        String withheldApprove = JSON.writeValueAsString(Map.of("expectedFaqVersion", 7));
        String restoredApprove = JSON.writeValueAsString(Map.of("expectedFaqVersion", 7));
        String missingApprove = JSON.writeValueAsString(Map.of("expectedFaqVersion", 0));
        post("anonymous-approve", null, approvePath, approveBody, 401);
        post("wrong-role-approve", customer, approvePath, approveBody, 403);
        post("self-approve", agent, approvePath, approveBody, 409);
        var approved = data(post("reviewer-approve", reviewer, approvePath, approveBody, 202));
        assertThat(approved.path("faq").path("faq").path("version").asInt()).isEqualTo(7);
        var approveOnce = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (approveOnce.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
        try { post("permission-revoked-after-faq-approve", reviewer, keptApprovePath, withheldApprove, 403); }
        finally { restore(); doCallRealMethod().when(repository).approveAndEnqueue(anyLong(), anyLong(),
                anyInt(), anyLong(), anyLong(), anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any()); }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_faq_version WHERE id=? AND approved_by IS NULL",
                Integer.class, Long.parseUnsignedLong(keptDraftId))).isEqualTo(1);
        var restoredApproved = data(post("grant-restored-approve", reviewer, keptApprovePath, restoredApprove, 202));
        assertThat(restoredApproved.path("faq").path("faq").path("version").asInt()).isEqualTo(8);
        post("invalid-approve-id", reviewer, "/0/versions/1/approve", approveBody, 400);
        var missingApproveOnce = new AtomicBoolean();
        doAnswer(inv -> {
            try {
                return inv.callRealMethod();
            } finally {
                if (missingApproveOnce.compareAndSet(false, true)) {
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        }).when(repository).findDetail(anyLong());
        try { post("permission-revoked-after-missing-faq-approve", reviewer,
                "/998199/versions/998199/approve", missingApprove, 403); }
        finally { restore(); doCallRealMethod().when(repository).findDetail(anyLong()); }
        post("missing-faq-approve", reviewer, "/998199/versions/998199/approve", missingApprove, 404);
        facts.putAll(Map.of("seededRows", 1, "modelBudgetAttempts", 0, "readAfterRevocation", true,
                "detailReadAfterRevocation", true, "createWriteAfterRevocation", true,
                "createdRows", 2, "draftWriteAfterRevocation", true, "draftRows", 2,
                "updateDraftWriteAfterRevocation", true, "updateDraftRows", 2));
        facts.put("submitWriteAfterRevocation", true);
        facts.put("submittedRows", 2);
        facts.put("approveWriteAfterRevocation", true);
        facts.put("approvedRows", 2);
        completed = true;
    }

    void seed() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998001,'faq_list_agent',?,'Synthetic faq','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998002,'faq_list_customer',?,'Synthetic faq','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998003,'faq_list_reviewer',?,'Synthetic faq','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998001,id FROM sys_role WHERE role_code='CUSTOMER_SERVICE'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998002,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998003,id FROM sys_role WHERE role_code='CUSTOMER_SERVICE'");
        jdbc.update("""
                INSERT INTO ai_faq(id,faq_code,title,status,created_by,version)
                VALUES (998100,'FAQ-LIST-IT','Synthetic FAQ list','ENABLED',998001,0)
                """);
    }
    void revoke() {
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='CUSTOMER_SERVICE' AND p.permission_code='faq:manage'");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='faq:manage' WHERE r.role_code='CUSTOMER_SERVICE'");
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
        if (expected == 200) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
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
        if (expected == 200 || expected == 201 || expected == 202) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    HttpResponse<String> put(String name, String token, String path, String body, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(BASE + path)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var result = http.send(builder.PUT(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    @AfterEach void save() throws Exception {
        var output = Path.of("target/gates/faq-list-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "Actual JWT/MySQL/Redis FAQ list/detail/create/draft/update/submit/approve; findPage/findDetail/create/createDraftVersion/updateDraft/submit/approveAndEnqueue SQL then independent committed revocation withholds page/detail/write."));
    }
}
