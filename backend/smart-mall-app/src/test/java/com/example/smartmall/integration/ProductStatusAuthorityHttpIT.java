package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import com.example.smartmall.catalog.infrastructure.JdbcProductStatusRepository;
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
class ProductStatusAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticProductStatus123!";
    static final String PATH = "/admin/products/997351001/status";
    static final String BODY = "{\"status\":\"PENDING_REVIEW\",\"version\":2}";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("product_status_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean JdbcProductStatusRepository repository;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterProductStatusWithholdsTheWrite() throws Exception {
        seed();
        String admin = login("product_status_auth_admin"), customer = login("product_status_auth_customer");
        get("admin-list", admin, "/admin/products", 200);
        patch("anonymous-status", null, PATH, BODY, 401);
        patch("wrong-role-status", customer, PATH, BODY, 403);
        revoke();
        try { patch("warm-jwt-status-revoked", admin, PATH, BODY, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            patch("warm-auth-db-unavailable", admin, PATH, BODY, 503);
        }
        get("sql-restored-list", admin, "/admin/products", 200);
        var once = new AtomicBoolean();
        doAnswer(inv -> {
            Object result = inv.callRealMethod();
            if (once.compareAndSet(false, true)) {
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(repository).updateStatus(anyLong(), anyString(), anyLong(), anyLong(), any(LocalDateTime.class));
        try { patch("permission-revoked-after-product-status", admin, PATH, BODY, 403); }
        finally { restore(); reset(repository); }
        assertThat(status()).isEqualTo("DRAFT");
        assertThat(version()).isEqualTo(2);
        var updated = data(patch("grant-restored-status", admin, PATH, BODY, 200));
        assertThat(updated.path("product").path("status").asText()).isEqualTo("PENDING_REVIEW");
        assertThat(updated.path("product").path("mysqlVersion").asInt()).isEqualTo(3);
        patch("invalid-status-body", admin, PATH, "{\"status\":\"UNKNOWN\",\"version\":3}", 400);
        facts.putAll(Map.of("seededRows", 4, "modelBudgetAttempts", 0, "chatBudgetAttempts", 0,
                "embeddingBudgetAttempts", 0, "writeAfterRevocation", true,
                "productId", updated.path("product").path("id").asText()));
        facts.put("status", updated.path("product").path("status").asText());
        facts.put("mysqlVersion", updated.path("product").path("mysqlVersion").asInt());
        completed = true;
    }

    String status() {
        return jdbc.queryForObject("SELECT status FROM mall_product WHERE id=997351001", String.class);
    }
    int version() {
        return jdbc.queryForObject("SELECT version FROM mall_product WHERE id=997351001", Integer.class);
    }
    void seed() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997351,'product_status_auth_admin',?,'Synthetic product status','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997352,'product_status_auth_customer',?,'Synthetic product status','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997351,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997352,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (997351003,'PRODUCT-STATUS-AUTH-CAT','Synthetic product status')");
        jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,version,created_by,updated_by) VALUES (997351001,'PRODUCT-STATUS-AUTH',997351003,'Synthetic product status','DRAFT',2,997351,997351)");
    }
    void revoke() {
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='catalog:manage'");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='catalog:manage' WHERE r.role_code='PLATFORM_ADMIN'");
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
    HttpResponse<String> get(String name, String token, String path, int expected) throws Exception {
        return call(name, "GET", path, token, null, expected);
    }
    HttpResponse<String> patch(String name, String token, String path, String body, int expected) throws Exception {
        return call(name, "PATCH", path, token, body, expected);
    }
    HttpResponse<String> call(String name, String method, String path, String token, String body, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).method(method,
                body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.header("Content-Type", "application/json").header("Origin", "http://localhost:5173");
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    @AfterEach void save() throws Exception {
        var output = Path.of("target/gates/product-status-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "Actual JWT/MySQL/Redis product status; filters parsed before authorize; SQL status update then independent committed catalog:manage revocation rolls back the row."));
    }
}
