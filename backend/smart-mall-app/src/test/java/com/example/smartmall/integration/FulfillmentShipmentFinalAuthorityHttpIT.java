package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import com.example.smartmall.fulfillment.infrastructure.JdbcFulfillmentShipmentRepository;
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
class FulfillmentShipmentFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticFulfillmentShipFence123!";
    static final String PATH = "/admin/fulfillment/shipments/998371400/ship";
    static final String LIST = "/admin/fulfillment/orders";
    static final String BODY = "{\"carrierCode\":\"SF\",\"carrierName\":\"Synthetic carrier\",\"trackingNo\":\"SYN-FENCE-371\",\"version\":0}";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("fulfillment_shipment_final_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean JdbcFulfillmentShipmentRepository shipments;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String, Object>> requests = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAfterFulfillmentShipmentWriteRollsBack() throws Exception {
        seedActors();
        String admin = login("fulfillment_ship_auth_admin");
        String customer = login("fulfillment_ship_auth_customer");
        call("admin-list", "GET", LIST, admin, null, 200);
        seedOrder();
        call("anonymous-ship", "POST", PATH, null, BODY, 401);
        call("wrong-role-ship", "POST", PATH, customer, BODY, 403);
        revoke();
        try { call("warm-jwt-ship-revoked", "POST", PATH, admin, BODY, 403); }
        finally { restore(); }
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            call("warm-auth-db-unavailable", "POST", PATH, admin, BODY, 503);
        }
        call("sql-restored-list", "GET", LIST, admin, null, 200);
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
        }).when(shipments).markShipmentShipped(anyLong(), anyInt(), anyString(), anyString(), anyString(), any());
        try { call("permission-revoked-after-fulfillment-shipment", "POST", PATH, admin, BODY, 403); }
        finally { restore(); reset(shipments); }
        assertThat(shipmentStatus()).isEqualTo("PICKING");
        assertThat(orderStatus()).isEqualTo("PICKING");
        JsonNode shipped = JSON.readTree(call("grant-restored-ship", "POST", PATH, admin, BODY, 200).body()).path("data");
        call("invalid-shipment-id", "POST", "/admin/fulfillment/shipments/not-an-id/ship", admin, BODY, 400);
        facts.put("seededRows", 2);
        facts.put("modelBudgetAttempts", 0);
        facts.put("chatBudgetAttempts", 0);
        facts.put("embeddingBudgetAttempts", 0);
        facts.put("writeAfterRevocation", true);
        facts.put("orderId", "998371100");
        facts.put("warehouseId", "998371050");
        facts.put("shipmentId", "998371400");
        facts.put("shipmentStatus", shipped.path("shipmentStatus").asText());
        completed = true;
    }

    String shipmentStatus() {
        return jdbc.queryForObject("SELECT status FROM mall_shipment WHERE id=998371400", String.class);
    }
    String orderStatus() {
        return jdbc.queryForObject("SELECT status FROM mall_order WHERE id=998371100", String.class);
    }
    void seedActors() {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998371,'fulfillment_ship_auth_admin',?,'Synthetic fulfillment ship','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998371,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998372,'fulfillment_ship_auth_customer',?,'Synthetic fulfillment ship','ACTIVE')", hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998372,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (998371050,'SHIP-FENCE-WH','Synthetic ship fence','ENABLED')");
    }
    void seedOrder() {
        jdbc.update("INSERT INTO mall_category (id, category_code, name, level, path, status) VALUES (998371010, 'SHIP_FENCE_CAT', 'Ship fence category', 1, '/', 'ENABLED')");
        jdbc.update("INSERT INTO mall_product (id, product_no, category_id, title, status, created_by, updated_by) VALUES (998371020, 'SHIP-FENCE-ON', 998371010, 'Ship fence product', 'ON_SALE', 998372, 998372)");
        jdbc.update("INSERT INTO mall_sku (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order) VALUES (998371030, 998371020, 'SHIP-FENCE-SKU', JSON_OBJECT('Color', 'Black'), UNHEX(SHA2('ship-fence-sku', 256)), 20.00, 'ENABLED', 10)");
        jdbc.update("INSERT INTO mall_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty) VALUES (998371070, 998371050, 998371030, 10, 2)");
        jdbc.update("""
                INSERT INTO mall_order
                  (id, order_no, user_id, status, subtotal, discount_amount,
                   shipping_fee, payable_amount, paid_amount, idempotency_key,
                   request_hash, preview_token_hash, source, paid_at, version)
                VALUES (998371100, 'SHIP-FENCE-1', 998372, 'PICKING', 40.00, 0.00,
                        0.00, 40.00, 40.00, 'ship-fence-key',
                        UNHEX(SHA2('ship-fence-order', 256)), UNHEX(SHA2('ship-fence-preview', 256)),
                        'WEB', '2026-11-02 10:00:00.000', 2)
                """);
        jdbc.update("""
                INSERT INTO mall_order_item
                  (id, order_id, product_id, sku_id, product_no_snapshot,
                   sku_code_snapshot, title_snapshot, spec_snapshot, unit_price,
                   quantity, discount_amount, line_amount)
                VALUES (998371200, 998371100, 998371020, 998371030, 'SHIP-FENCE-ON',
                        'SHIP-FENCE-SKU', 'Ship fence product', JSON_OBJECT('Color', 'Black'),
                        20.00, 2, 0.00, 40.00)
                """);
        jdbc.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (998371080, 998371050, 998371030, 998371100, 'RESERVE', 'ship-fence-reserve',
                        0, 2, 10, 10, 0, 2, 'Synthetic ship fence reservation', 998372,
                        '01M6FCM0000000000000000002')
                """);
        jdbc.update("INSERT INTO mall_shipment (id, shipment_no, order_id, warehouse_id, status, version) VALUES (998371400, 'SHP-FENCE-371', 998371100, 998371050, 'PICKING', 0)");
        jdbc.update("INSERT INTO mall_shipment_item (shipment_id, order_item_id, quantity) VALUES (998371400, 998371200, 2)");
    }
    void revoke() {
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=998371");
    }
    void restore() {
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 998371,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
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
        if (body != null) builder.header("Content-Type", "application/json").header("Origin", "http://localhost:5173");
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
        var output = Path.of("target/gates/fulfillment-shipment-final-authority-http.json");
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "JWT/MySQL/Redis admin fulfillment shipment write final authority; SQL markShipmentShipped then independent committed PLATFORM_ADMIN role revocation rolls back the shipment. No model."));
    }
}
