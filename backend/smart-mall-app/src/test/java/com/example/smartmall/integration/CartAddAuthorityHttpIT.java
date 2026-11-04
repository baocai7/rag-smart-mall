package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.trade.infrastructure.JdbcCartRepository;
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
        "spring.elasticsearch.uris=http://127.0.0.1:1",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class CartAddAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticCartAdd123!";
    static final String PATH = "/cart/items";
    static final long SKU_ID = 997931030L;
    static final String BODY = "{\"skuId\":997931030,\"quantity\":1}";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("cart_add_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean JdbcCartRepository repository;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterCartAddWithholdsTheRow() throws Exception {
        seed();
        String customer = login("cart_add_auth_customer"), admin = login("cart_add_auth_admin");
        get("customer-read", customer, 200);
        post("anonymous-add", null, BODY, 401);
        post("wrong-role-add", admin, BODY, 403);
        revoke();
        try { post("warm-jwt-add-revoked", customer, BODY, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            post("warm-auth-db-unavailable", customer, BODY, 503);
        }
        get("sql-restored-read", customer, 200);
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
        }).when(repository).createItem(anyLong(), anyLong(), anyLong(), anyInt());
        try { post("permission-revoked-after-cart-add", customer, BODY, 403); }
        finally { restore(); reset(repository); }
        assertThat(itemCount()).isZero();
        var created = data(post("grant-restored-add", customer, BODY, 201));
        assertThat(created.path("items").isArray()).isTrue();
        assertThat(created.path("items").size()).isOne();
        assertThat(itemCount()).isOne();
        post("invalid-add-body", customer, "{\"skuId\":0,\"quantity\":1}", 400);
        facts.putAll(Map.of("seededRows", 2, "modelBudgetAttempts", 0, "chatBudgetAttempts", 0,
                "embeddingBudgetAttempts", 0, "writeAfterRevocation", true,
                "skuId", Long.toUnsignedString(SKU_ID), "listedAfterCreate", itemCount()));
        completed = true;
    }

    int itemCount() {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id=997931 AND ci.sku_id=?
                """, Integer.class, SKU_ID);
        return count == null ? 0 : count;
    }
    void seed() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997931,'cart_add_auth_customer',?,'Synthetic cart add','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997932,'cart_add_auth_admin',?,'Synthetic cart add','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997931,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997932,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("""
                INSERT INTO mall_category (id, category_code, name, level, path, status)
                VALUES (997931010, 'CART_ADD_CAT', 'Cart add category', 1, '/', 'ENABLED')
                """);
        jdbc.update("""
                INSERT INTO mall_product (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (997931020, 'CART-ADD-ON', 997931010, 'Cart add product', 'ON_SALE', 997931, 997931)
                """);
        jdbc.update("""
                INSERT INTO mall_sku (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order)
                VALUES (997931030, 997931020, 'CART-ADD-VALID', JSON_OBJECT('Color', 'Black'),
                        UNHEX(SHA2('cart-add-valid', 256)), 89.90, 'ENABLED', 10)
                """);
        jdbc.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES (997931050, 'CART_ADD_WH', 'Cart add warehouse', 'ENABLED')
                """);
        jdbc.update("""
                INSERT INTO mall_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty)
                VALUES (997931070, 997931050, 997931030, 120, 0)
                """);
    }
    void revoke() {
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=997931");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 997931,id FROM sys_role WHERE role_code='CUSTOMER'");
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
    HttpResponse<String> get(String name, String token, int expected) throws Exception {
        return call(name, "GET", "/cart", token, null, expected);
    }
    HttpResponse<String> post(String name, String token, String body, int expected) throws Exception {
        return call(name, "POST", PATH, token, body, expected);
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
        var output = Path.of("target/gates/cart-add-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "Actual JWT/MySQL/Redis customer cart add; SQL createItem then independent committed CUSTOMER role revocation withholds the row."));
    }
}
