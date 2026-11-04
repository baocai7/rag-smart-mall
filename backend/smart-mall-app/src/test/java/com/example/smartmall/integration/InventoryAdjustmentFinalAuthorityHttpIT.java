package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import com.example.smartmall.fulfillment.infrastructure.JdbcInventoryAdjustmentRepository;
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
class InventoryAdjustmentFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticInventoryAdjustFence123!";
    static final String PATH = "/admin/inventory/998401070/adjustments";
    static final String LIST = "/admin/warehouses";
    static final String BODY = "{\"deltaOnHand\":1,\"version\":0,\"reason\":\"Synthetic fence count\"}";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("inventory_adjustment_final_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean JdbcInventoryAdjustmentRepository adjustments;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterInventoryAdjustmentWriteRollsBack() throws Exception {
        seedActors();
        String admin = login("inventory_adjust_auth_admin");
        String customer = login("inventory_adjust_auth_customer");
        call("admin-list", "GET", LIST, admin, null, 200);
        seedInventory();
        call("anonymous-adjustment", "POST", PATH, null, BODY, 401);
        call("wrong-role-adjustment", "POST", PATH, customer, BODY, 403);
        revoke();
        try { call("warm-jwt-adjustment-revoked", "POST", PATH, admin, BODY, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            call("warm-auth-db-unavailable", "POST", PATH, admin, BODY, 503);
        }
        call("sql-restored-list", "GET", LIST, admin, null, 200);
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
        }).when(adjustments).insertAdjustment(any());
        try { call("permission-revoked-after-inventory-adjustment", "POST", PATH, admin, BODY, 403); }
        finally { restore(); reset(adjustments); }
        assertThat(onHand()).isEqualTo(10);
        assertThat(adjustmentCount()).isZero();
        JsonNode created = JSON.readTree(call("grant-restored-adjustment", "POST", PATH, admin, BODY, 200).body()).path("data");
        call("invalid-adjustment-id", "POST", "/admin/inventory/not-an-id/adjustments", admin, BODY, 400);
        facts.put("seededRows", 2);
        facts.put("modelBudgetAttempts", 0);
        facts.put("chatBudgetAttempts", 0);
        facts.put("embeddingBudgetAttempts", 0);
        facts.put("writeAfterRevocation", true);
        facts.put("warehouseId", "998401050");
        facts.put("inventoryId", "998401070");
        facts.put("ledgerId", created.path("ledgerId").asText());
        facts.put("afterOnHand", created.path("afterOnHand").asInt());
        completed = true;
    }

    int onHand() {
        Integer value = jdbc.queryForObject("SELECT on_hand_qty FROM mall_inventory WHERE id=998401070", Integer.class);
        return value == null ? 0 : value;
    }
    int adjustmentCount() {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM mall_inventory_log WHERE warehouse_id=998401050 AND sku_id=998401030 AND biz_type='ADJUST'",
                Integer.class);
        return count == null ? 0 : count;
    }
    void seedActors() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998401,'inventory_adjust_auth_admin',?,'Synthetic inventory adjust fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998401,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998402,'inventory_adjust_auth_customer',?,'Synthetic inventory adjust fence','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998402,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (998401050,'ADJ-FENCE-WH','Synthetic adjust fence','ENABLED')");
    }
    void seedInventory() {
        jdbc.update("INSERT INTO mall_category (id, category_code, name, level, path, status) VALUES (998401010, 'ADJ_FENCE_CAT', 'Adjust fence category', 1, '/', 'ENABLED')");
        jdbc.update("INSERT INTO mall_product (id, product_no, category_id, title, status, created_by, updated_by) VALUES (998401020, 'ADJ-FENCE-ON', 998401010, 'Adjust fence product', 'ON_SALE', 998402, 998402)");
        jdbc.update("INSERT INTO mall_sku (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order) VALUES (998401030, 998401020, 'ADJ-FENCE-SKU', JSON_OBJECT('Color', 'Black'), UNHEX(SHA2('adj-fence-sku', 256)), 20.00, 'ENABLED', 10)");
        jdbc.update("INSERT INTO mall_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty) VALUES (998401070, 998401050, 998401030, 10, 0)");
    }
    void revoke() {
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=998401");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 998401,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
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
        if (body != null) {
            builder.header("Content-Type", "application/json").header("Origin", "http://localhost:5173")
                    .header("Idempotency-Key", "adj-fence-" + UUID.randomUUID());
        }
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", result.statusCode()));
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        if (expected == 200) {
            assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        }
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        return result;
    }
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    @AfterEach void save() throws Exception {
        var output = Path.of("target/gates/inventory-adjustment-final-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "JWT/MySQL/Redis admin inventory adjustment write final authority; SQL insertAdjustment then independent committed PLATFORM_ADMIN role revocation rolls back the ADJUST. No model."));
    }
}
