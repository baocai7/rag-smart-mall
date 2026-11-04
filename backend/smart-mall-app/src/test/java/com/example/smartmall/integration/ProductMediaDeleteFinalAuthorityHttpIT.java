package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import com.example.smartmall.catalog.infrastructure.JdbcProductMediaWriteRepository;
import com.example.smartmall.test.JwtTestKeys;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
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
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class ProductMediaDeleteFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticMediaDeleteFence123!";
    static final String PATH = "/admin/products/998801001/media/998801004?productVersion=1";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("media_delete_final_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @Autowired PlatformTransactionManager transactions;
    @MockitoSpyBean JdbcProductMediaWriteRepository repository;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterMediaDeleteWithholdsTheRow() throws Exception {
        seedActors();
        String admin = login("media_delete_fence_admin");
        String customer = login("media_delete_fence_customer");
        seedProduct();
        get("admin-list", admin, "/admin/products", 200);
        delete("anonymous-delete", null, PATH, 401);
        delete("wrong-role-delete", customer, PATH, 403);
        revoke();
        try { delete("warm-jwt-delete-revoked", admin, PATH, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            delete("warm-auth-db-unavailable", admin, PATH, 503);
        }
        get("sql-restored-list", admin, "/admin/products", 200);
        var once = new AtomicBoolean();
        new TransactionTemplate(transactions).executeWithoutResult(status ->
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
                }).when(repository).delete(anyLong(), anyLong()));
        try { delete("permission-revoked-after-media-delete", admin, PATH, 403); }
        finally { restore(); reset(repository); }
        assertThat(liveCount()).isOne();
        assertThat(fileCount()).isOne();
        delete("grant-restored-delete", admin, PATH, 204);
        assertThat(liveCount()).isZero();
        assertThat(fileCount()).isOne();
        delete("invalid-delete-version", admin, "/admin/products/998801001/media/998801004?productVersion=-1", 400);
        facts.putAll(Map.of("seededRows", 6, "modelBudgetAttempts", 0, "chatBudgetAttempts", 0,
                "embeddingBudgetAttempts", 0, "writeAfterRevocation", true,
                "productId", "998801001"));
        facts.put("fileId", "998801004");
        facts.put("deleted", true);
        completed = true;
    }

    int liveCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM mall_product_media WHERE product_id=998801001 AND file_id=998801004", Integer.class);
    }
    int fileCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE id=998801004 AND deleted_at IS NULL", Integer.class);
    }
    void seedActors() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998801,'media_delete_fence_admin',?,'Synthetic media delete fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998801,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998802,'media_delete_fence_customer',?,'Synthetic media delete fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998802,id FROM sys_role WHERE role_code='CUSTOMER'");
    }
    void seedProduct() {
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (998801050,'MEDIA-DELETE-FENCE-CAT','Synthetic media delete fence')");
        jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,version,created_by,updated_by) VALUES (998801001,'MEDIA_DELETE_FENCE_P',998801050,'Synthetic media delete fence','DRAFT',1,998801,998801)");
        jdbc.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes, sha256, biz_type, status, created_by)
                VALUES (998801004, 'smart-mall-media-test', 'products/media-delete-fence.png', 'media-delete-fence.png',
                        'image/png', 128, UNHEX(SHA2('media-delete-fence', 256)), 'PRODUCT_MEDIA', 'ACTIVE', 998801)
                """);
        jdbc.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (998801005, 998801001, 998801004, 'IMAGE', 0, 0, 'Synthetic media delete fence')
                """);
    }
    void revoke() {
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=998801");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 998801,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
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
    HttpResponse<String> get(String name, String token, String path, int expected) throws Exception {
        return call(name, "GET", path, token, expected);
    }
    HttpResponse<String> delete(String name, String token, String path, int expected) throws Exception {
        return call(name, "DELETE", path, token, expected);
    }
    HttpResponse<String> call(String name, String method, String path, String token, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).method(method,
                HttpRequest.BodyPublishers.noBody());
        if (token != null) builder.header("Authorization", "Bearer " + token);
        builder.header("Origin", "http://localhost:5173");
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200 || expected == 204) {
            assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        }
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    @AfterEach void save() throws Exception {
        var output = Path.of("target/gates/product-media-delete-actor-final-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "JWT/MySQL/Redis product media delete write final authority; SQL delete then independent committed PLATFORM_ADMIN role revocation rolls back the row. No model."));
    }
}
