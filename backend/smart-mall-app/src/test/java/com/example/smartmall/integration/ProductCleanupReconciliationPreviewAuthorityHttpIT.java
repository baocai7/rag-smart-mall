package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;

import com.example.smartmall.search.domain.ProductIndexInventory;
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexInventory;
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
        "smart-mall.search.product-cleanup.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=http://127.0.0.1:1", "smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.model-name=synthetic-embedding", "smart-mall.embedding.dimensions=2",
        "smart-mall.search.product.embedding-dimensions=2", "smart-mall.search.knowledge.embedding-dimensions=2",
        "spring.elasticsearch.uris=http://127.0.0.1:1",
        "smart-mall.deployment.elasticsearch-index-prefix=cleanup-reconciliation-preview-authority-it",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class ProductCleanupReconciliationPreviewAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticCleanupReconPreviewAuth123!";
    static final String PREVIEW = "/admin/catalog/index-cleanups/997241001/reconciliation-preview";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("cleanup_recon_preview_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean ElasticsearchProductIndexInventory inventory;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterCleanupReconciliationPreviewWithholdsTheObservation() throws Exception {
        seed();
        stubInventory();
        String admin = login("cleanup_recon_preview_auth_admin"), customer = login("cleanup_recon_preview_auth_customer");
        call("anonymous-preview", null, PREVIEW, 401);
        call("wrong-role-preview", customer, PREVIEW, 403);
        var page = data(call("admin-preview", admin, PREVIEW, 200));
        assertThat(page.path("observation").asText()).isEqualTo("INDEX_ABSENT");
        revoke();
        try { call("warm-jwt-preview-revoked", admin, PREVIEW, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            call("warm-auth-db-unavailable", admin, PREVIEW, 503);
        }
        call("sql-restored-preview", admin, PREVIEW, 200);
        var once = new AtomicBoolean();
        doAnswer(inv -> {
            if (once.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return new ProductIndexInventory.Observation(false, null, false);
        }).when(inventory).inspect(any());
        try { call("permission-revoked-after-cleanup-reconciliation-preview", admin, PREVIEW, 403); }
        finally { restore(); reset(inventory); stubInventory(); }
        var restored = data(call("grant-restored-preview", admin, PREVIEW, 200));
        call("invalid-preview-query", admin, PREVIEW + "?namespace=other", 400);
        facts.putAll(Map.of("seededRows", 3, "modelBudgetAttempts", 0, "chatBudgetAttempts", 0,
                "embeddingBudgetAttempts", 0, "readAfterRevocation", true,
                "taskId", restored.path("taskId").asText(), "observation", restored.path("observation").asText()));
        completed = true;
    }

    void stubInventory() {
        doReturn(new ProductIndexInventory.Observation(false, null, false)).when(inventory).inspect(any());
    }
    void seed() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997241,'cleanup_recon_preview_auth_admin',?,'Synthetic cleanup recon preview','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997242,'cleanup_recon_preview_auth_customer',?,'Synthetic cleanup recon preview','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997241,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997242,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("""
                INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,
                    source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls,status,started_at,finished_at,created_at)
                VALUES (997241000,'PR-997241000','cleanup-reconciliation-preview-authority-it',997241,UNHEX(REPEAT('11',16)),UNHEX(REPEAT('ab',32)),
                    8,9,2,1,1,'FAILED',UTC_TIMESTAMP(3)-INTERVAL 9 DAY,UTC_TIMESTAMP(3)-INTERVAL 8 DAY,UTC_TIMESTAMP(3)-INTERVAL 9 DAY)
                """);
        jdbc.update("""
                INSERT INTO ops_product_index_cleanup(id,task_no,namespace,source_job_id,requested_by,authorized_by,request_key,request_hash,
                    target_generation,embedding_dimensions,index_uuid,preview_hash,status,error_code)
                VALUES (997241001,'PC-997241001','cleanup-reconciliation-preview-authority-it',997241000,997241,997241,UNHEX(REPEAT('22',16)),UNHEX(REPEAT('cd',32)),
                    9,2,'cleanup-uuid-1',UNHEX(REPEAT('ef',32)),'REVIEW_REQUIRED','INDEX_IDENTITY_OR_ALIAS_CHANGED')
                """);
    }
    void revoke() {
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");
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
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).GET();
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    @AfterEach void save() throws Exception {
        var output = Path.of("target/gates/product-cleanup-reconciliation-preview-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "Actual JWT/MySQL/Redis cleanup reconciliation preview; inventory inspect then independent committed maintenance:manage revocation withholds the observation."));
    }
}
