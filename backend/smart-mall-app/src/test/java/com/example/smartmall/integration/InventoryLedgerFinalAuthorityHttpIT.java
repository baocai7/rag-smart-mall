package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.fulfillment.infrastructure.JdbcFulfillmentReadRepository;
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
        "spring.elasticsearch.uris=http://127.0.0.1:1",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class InventoryLedgerFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticInventoryLedgerFence123!";
    static final String PATH = "/admin/inventory/998351070/logs";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("inventory_ledger_final_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean JdbcFulfillmentReadRepository inventory;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterInventoryLedgerReadWithholdsThePage() throws Exception {
        seed();
        String admin = login("inventory_ledger_auth_admin");
        String customer = login("inventory_ledger_auth_customer");
        call("anonymous-list", "GET", PATH, null, 401);
        call("wrong-role-list", "GET", PATH, customer, 403);
        JsonNode page = JSON.readTree(call("admin-list", "GET", PATH, admin, 200).body()).path("data");
        assertThat(page.path("items").isArray()).isTrue();
        revoke();
        try { call("warm-jwt-list-revoked", "GET", PATH, admin, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            call("warm-auth-db-unavailable", "GET", PATH, admin, 503);
        }
        call("sql-restored-list", "GET", PATH, admin, 200);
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
        }).when(inventory).findInventoryLedger(any(WarehouseAccessScope.class), anyLong(), anyInt(), anyInt());
        try { call("permission-revoked-after-inventory-ledger", "GET", PATH, admin, 403); }
        finally { restore(); reset(inventory); }
        JsonNode restored = JSON.readTree(call("grant-restored-list", "GET", PATH, admin, 200).body()).path("data");
        call("invalid-list-query", "GET", "/admin/inventory/not-an-id/logs", admin, 400);
        facts.put("seededRows", 2);
        facts.put("modelBudgetAttempts", 0);
        facts.put("chatBudgetAttempts", 0);
        facts.put("embeddingBudgetAttempts", 0);
        facts.put("readAfterRevocation", true);
        facts.put("listed", restored.path("items").size());
        facts.put("inventoryId", "998351070");
        facts.put("warehouseId", "998351050");
        completed = true;
    }

    void seed() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998351,'inventory_ledger_auth_admin',?,'Synthetic inventory ledger','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998351,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998352,'inventory_ledger_auth_customer',?,'Synthetic inventory ledger','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998352,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO mall_category (id, category_code, name, level, path, status) VALUES (998351010, 'INV_LEDGER_CAT', 'Inventory ledger category', 1, '/', 'ENABLED')");
        jdbc.update("INSERT INTO mall_product (id, product_no, category_id, title, status, created_by, updated_by) VALUES (998351020, 'INV-LEDGER-ON', 998351010, 'Inventory ledger product', 'ON_SALE', 998351, 998351)");
        jdbc.update("INSERT INTO mall_sku (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order) VALUES (998351030, 998351020, 'INV-LEDGER-VALID', JSON_OBJECT('Color', 'Black'), UNHEX(SHA2('inv-ledger-valid', 256)), 89.90, 'ENABLED', 10)");
        jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (998351050,'INV-LEDGER-WH','Synthetic inventory ledger','ENABLED')");
        jdbc.update("INSERT INTO mall_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty) VALUES (998351070, 998351050, 998351030, 12, 0)");
        jdbc.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES
                  (998351080, 998351050, 998351030, 'RESERVE', 'inv-ledger-fence-reserve',
                   0, 2, 12, 12, 0, 2, 'Synthetic ledger fence', 998351,
                   '01M6FENC000000000000000001')
                """);
    }
    void revoke() {
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=998351");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 998351,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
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
    HttpResponse<String> call(String name, String method, String path, String token, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).method(method, HttpRequest.BodyPublishers.noBody());
        if (token != null) builder.header("Authorization", "Bearer " + token);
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
        var output = Path.of("target/gates/inventory-ledger-final-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "JWT/MySQL/Redis admin inventory ledger read final authority; SQL findInventoryLedger then independent committed PLATFORM_ADMIN role revocation withholds the page. No model."));
    }
}
