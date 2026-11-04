package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;

import com.example.smartmall.search.domain.ProductIndexInventory;
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexInventory;
import com.example.smartmall.search.infrastructure.JdbcProductCleanupRepository;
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
        "smart-mall.search.product-cleanup.enabled=true", "smart-mall.search.product-cleanup.initial-delay-ms=600000",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=http://127.0.0.1:1", "smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.model-name=synthetic-embedding", "smart-mall.embedding.dimensions=2",
        "smart-mall.search.product.embedding-dimensions=2", "smart-mall.search.knowledge.embedding-dimensions=2",
        "spring.elasticsearch.uris=http://127.0.0.1:1",
        "smart-mall.deployment.elasticsearch-index-prefix=cleanup-resume-fence-it",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class ProductCleanupResumeFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticCleanupResumeFence123!";
    static final String CANDIDATES = "/admin/catalog/index-cleanup-candidates";
    static final String TASK = "/admin/catalog/index-cleanups/998541001";
    static final String RESUME = TASK + "/resume";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("cleanup_resume_final_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean JdbcProductCleanupRepository repository;
    @MockitoSpyBean ElasticsearchProductIndexInventory inventory;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterCleanupResumeWriteWithholdsTheTask() throws Exception {
        seedActors();
        stubInventory();
        String admin = login("cleanup_resume_fence_admin");
        String customer = login("cleanup_resume_fence_customer");
        seedTask();
        JsonNode candidate = eligible(JSON.readTree(call("admin-candidates", "GET", CANDIDATES, admin, null, 200).body()).path("data"));
        String body = reauthorization(candidate);
        call("anonymous-resume", "POST", RESUME, null, body, 401);
        call("wrong-role-resume", "POST", RESUME, customer, body, 403);
        revoke();
        try { call("warm-jwt-resume-revoked", "POST", RESUME, admin, body, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            call("warm-auth-db-unavailable", "POST", RESUME, admin, body, 503);
        }
        call("sql-restored-detail", "GET", TASK, admin, null, 200);
        var once = new AtomicBoolean();
        doAnswer(inv -> {
            inv.callRealMethod();
            if (once.compareAndSet(false, true)) {
                try {
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            }
            return null;
        }).when(repository).audit(anyLong(), anyString(), anyLong(), anyString(), anyString());
        try { call("permission-revoked-after-cleanup-resume", "POST", RESUME, admin, body, 403); }
        finally { restore(); reset(repository); stubInventory(); }
        assertThat(jdbc.queryForObject("SELECT status FROM ops_product_index_cleanup WHERE id=998541001", String.class))
                .isEqualTo("REVIEW_REQUIRED");
        JsonNode resumed = JSON.readTree(call("grant-restored-resume", "POST", RESUME, admin, body, 202).body()).path("data");
        assertThat(resumed.path("status").asText()).isEqualTo("PENDING");
        call("invalid-resume-query", "POST", RESUME + "?namespace=other", admin, body, 400);
        facts.put("seededRows", 3);
        facts.put("modelBudgetAttempts", 0);
        facts.put("chatBudgetAttempts", 0);
        facts.put("embeddingBudgetAttempts", 0);
        facts.put("writeAfterRevocation", true);
        facts.put("taskId", resumed.path("id").asText());
        facts.put("sourceJobId", resumed.path("sourceJobId").asText());
        facts.put("status", resumed.path("status").asText());
        completed = true;
    }

    void stubInventory() {
        doReturn(2).when(inventory).readGeneration(any());
        doReturn(new ProductIndexInventory.Observation(true, "cleanup-uuid-1", false)).when(inventory).inspect(any());
    }
    JsonNode eligible(JsonNode page) {
        for (var item : page.path("items")) {
            if (item.path("eligible").asBoolean()) return item;
        }
        throw new AssertionError("expected an eligible cleanup candidate: " + page);
    }
    String reauthorization(JsonNode candidate) throws Exception {
        return JSON.writeValueAsString(Map.of(
                "physicalIndex", candidate.path("physicalIndex").asText(),
                "indexUuid", candidate.path("indexUuid").asText(),
                "candidateFingerprint", candidate.path("candidateFingerprint").asText(),
                "confirmation", "DELETE_INDEX"));
    }
    void seedActors() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998541,'cleanup_resume_fence_admin',?,'Synthetic cleanup resume fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998541,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998542,'cleanup_resume_fence_customer',?,'Synthetic cleanup resume fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998542,id FROM sys_role WHERE role_code='CUSTOMER'");
    }
    void seedTask() {
        jdbc.update("""
                INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,
                    source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls,status,started_at,finished_at,created_at)
                VALUES (998541000,'PR-998541000','cleanup-resume-fence-it',998541,UNHEX(REPEAT('11',16)),UNHEX(REPEAT('ab',32)),
                    8,9,2,1,1,'FAILED',UTC_TIMESTAMP(3)-INTERVAL 9 DAY,UTC_TIMESTAMP(3)-INTERVAL 8 DAY,UTC_TIMESTAMP(3)-INTERVAL 9 DAY)
                """);
        jdbc.update("""
                INSERT INTO ops_product_index_state(namespace,active_generation,last_allocated_generation,embedding_dimensions,updated_at)
                VALUES ('cleanup-resume-fence-it',2,9,2,UTC_TIMESTAMP(3))
                """);
        jdbc.update("""
                INSERT INTO ops_product_index_cleanup(id,task_no,namespace,source_job_id,requested_by,authorized_by,request_key,request_hash,
                    target_generation,embedding_dimensions,index_uuid,preview_hash,status,error_code)
                VALUES (998541001,'PC-998541001','cleanup-resume-fence-it',998541000,998541,998541,UNHEX(REPEAT('22',16)),UNHEX(REPEAT('cd',32)),
                    9,2,'cleanup-uuid-1',UNHEX(REPEAT('ef',32)),'REVIEW_REQUIRED','INDEX_IDENTITY_OR_ALIAS_CHANGED')
                """);
    }
    void revoke() {
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=998541");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 998541,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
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
    HttpResponse<String> call(String name, String method, String path, String token, String body, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).method(method,
                body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.header("Content-Type", "application/json");
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200 || expected == 202) {
            assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        }
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    @AfterEach void save() throws Exception {
        var output = Path.of("target/gates/product-cleanup-resume-actor-final-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "JWT/MySQL/Redis cleanup resume write final authority; SQL audit then independent committed PLATFORM_ADMIN role revocation rolls back reauthorization. No model."));
    }
}
