package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** One buyer and one order from registration through receipt over actual loopback HTTP; no mocks. */
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class ShoppingJourneyHttpIT {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PASSWORD = "SyntheticJourney123!";
    private static final long STAFF_A = 919_001L, STAFF_B = 919_002L, CATEGORY = 919_003L,
            PRODUCT = 919_004L, SKU = 919_005L, WAREHOUSE_A = 919_010L, WAREHOUSE_B = 919_011L;
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("smart_mall_shopping_journey_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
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
    @Autowired PasswordEncoder passwords;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final List<Map<String, Object>> observations = new ArrayList<>();

    @Test
    @Timeout(90)
    void registeredBuyerChecksOutPaysReceivesTwoWarehousesAndReplaysWithoutDuplicateFacts() throws Exception {
        seedCatalogAndStaff();
        var registered = call("buyer-register", "POST", "/auth/register", null,
                Map.of("username", "journey_buyer", "phone", "13800138000", "password", PASSWORD, "agree", true), null, 201);
        long buyerId = Long.parseLong(registered.path("user").path("id").asText());
        assertThat(jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE id = ?", String.class, buyerId)).startsWith("$2");
        call("other-register", "POST", "/auth/register", null,
                Map.of("username", "journey_other", "phone", "13900139000", "password", PASSWORD, "agree", true), null, 201);
        String buyer = login("journey_buyer"), other = login("journey_other"), staffA = login("journey_staff_a"), staffB = login("journey_staff_b");
        var me = call("buyer-me", "GET", "/auth/me", buyer, null, null, 200);
        assertThat(me.path("roles").toString()).isEqualTo("[\"CUSTOMER\"]");
        call("public-product", "GET", "/products/" + PRODUCT, null, null, null, 200);
        call("guest-orders-denied", "GET", "/orders", null, null, null, 401);
        call("cart-add", "POST", "/cart/items", buyer, Map.of("skuId", SKU, "quantity", 3), null, 201);
        var address = call("address-create", "POST", "/users/me/addresses", buyer,
                Map.of("receiver", "Synthetic buyer", "phone", "13800138000", "provinceCode", "110000",
                        "cityCode", "110100", "districtCode", "110105", "detail", "Synthetic road 1", "isDefault", true), null, 201);
        String addressId = address.path("id").asText();
        call("other-address-preview-denied", "POST", "/checkout-previews", other, Map.of("addressId", addressId), null, 404);
        var preview = call("checkout-preview", "POST", "/checkout-previews", buyer, Map.of("addressId", addressId), null, 200);
        assertThat(preview.path("ready").asBoolean()).isTrue();
        assertThat(preview.path("items").size()).isEqualTo(1);
        assertThat(preview.path("payAmount").asText()).isEqualTo("89.70");
        var request = Map.of("addressId", addressId, "previewToken", preview.path("previewToken").asText());
        var order = call("order-create", "POST", "/orders", buyer, request, "journey-order", 201);
        String orderId = order.path("id").asText();
        var replay = call("order-replay-consumed-preview", "POST", "/orders", buyer, request, "journey-order", 200);
        assertThat(replay.path("id").asText()).isEqualTo(orderId);
        assertThat(order.path("payAmount").asText()).isEqualTo("89.70");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_cart_item ci JOIN mall_cart c ON c.id = ci.cart_id WHERE c.user_id = ?", Integer.class, buyerId)).isZero();
        assertThat(jdbc.queryForObject("SELECT SUM(reserved_qty) FROM mall_inventory WHERE sku_id = ?", Integer.class, SKU)).isEqualTo(3);
        call("other-order-denied", "GET", "/orders/" + orderId, other, null, null, 404);
        var payment = Map.of("orderId", orderId, "result", "SUCCESS");
        call("other-payment-denied", "POST", "/payments/mock-pay", other, payment, "journey-foreign-pay", 404);
        call("buyer-payment", "POST", "/payments/mock-pay", buyer, payment, "journey-pay", 201);
        call("buyer-payment-replay", "POST", "/payments/mock-pay", buyer, payment, "journey-pay", 200);
        call("buyer-staff-endpoint-denied", "GET", "/admin/fulfillment/orders", buyer, null, null, 403);
        String claimA = "/admin/fulfillment/orders/" + orderId + "/warehouses/" + WAREHOUSE_A + "/claim";
        String claimB = "/admin/fulfillment/orders/" + orderId + "/warehouses/" + WAREHOUSE_B + "/claim";
        call("staff-wrong-warehouse-denied", "POST", claimB, staffA, null, null, 403);
        var shipmentA = call("staff-a-claim", "POST", claimA, staffA, null, null, 201);
        String idA = shipmentA.path("shipmentId").asText();
        var first = call("staff-a-ship", "POST", "/admin/fulfillment/shipments/" + idA + "/ship", staffA,
                shipBody("JOURNEY-HTTP-A"), null, 200);
        assertThat(first.path("orderStatus").asText()).isEqualTo("PICKING");
        call("early-receipt-denied", "POST", "/orders/" + orderId + "/confirm", buyer, null, null, 409);
        var shipmentB = call("staff-b-claim", "POST", claimB, staffB, null, null, 201);
        String idB = shipmentB.path("shipmentId").asText();
        call("staff-other-shipment-denied", "POST", "/admin/fulfillment/shipments/" + idB + "/ship", staffA,
                shipBody("JOURNEY-HTTP-B"), null, 403);
        var second = call("staff-b-ship", "POST", "/admin/fulfillment/shipments/" + idB + "/ship", staffB,
                shipBody("JOURNEY-HTTP-B"), null, 200);
        assertThat(second.path("orderStatus").asText()).isEqualTo("SHIPPED");
        call("duplicate-shipping-denied", "POST", "/admin/fulfillment/shipments/" + idB + "/ship", staffB,
                shipBody("JOURNEY-HTTP-B"), null, 409);
        call("other-receipt-denied", "POST", "/orders/" + orderId + "/confirm", other, null, null, 404);
        call("buyer-receipt", "POST", "/orders/" + orderId + "/confirm", buyer, null, null, 200);
        call("buyer-receipt-replay", "POST", "/orders/" + orderId + "/confirm", buyer, null, null, 200);
        var finalOrder = call("buyer-final-order", "GET", "/orders/" + orderId, buyer, null, null, 200);
        assertThat(finalOrder.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(finalOrder.path("payAmount").asText()).isEqualTo("89.70");
        assertThat(finalOrder.path("addressSnapshot").path("detail").asText()).isEqualTo("Synthetic road 1");
        assertThat(count("SELECT COUNT(*) FROM mall_order")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM mall_payment WHERE status = 'SUCCESS'")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type = 'RESERVE'")).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type = 'SHIP_DEDUCT'")).isEqualTo(2);
        assertThat(count("SELECT SUM(reserved_qty) FROM mall_inventory")).isZero();
        assertThat(count("SELECT SUM(on_hand_qty) FROM mall_inventory")).isEqualTo(4);
        assertThat(count("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type = 'ORDER'")).isEqualTo(1);
        assertThat(count("SELECT SUM(shipped_qty) FROM mall_order_item")).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM mall_order_status_log WHERE to_status = 'COMPLETED' AND accepted = 1")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM mall_shipment_event WHERE event_type = 'SHIPPED'")).isEqualTo(2);
        Path output = Path.of(System.getProperty("smartmall.gate.shopping-output", "target/gates/shopping-http.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of("generatedAt", Instant.now().toString(),
                "scope", "Actual HTTP registration/login/cart/address/preview/order/mock payment/two warehouse shipment/receipt; no mocks or seeded order/payment/reservations",
                "limitations", "Synthetic catalog, stock and staff assignments; no real gateway, carrier callback, ES, provider or production capacity acceptance",
                "requests", observations, "facts", Map.of("orders", 1, "successfulPayments", 1, "reserveLogs", 2,
                        "shipDeductLogs", 2, "remainingOnHand", 4, "remainingReserved", 0, "shippedQuantity", 3, "orderOutbox", 1)));
    }

    private Map<String, Object> shipBody(String tracking) {
        return Map.of("carrierCode", "SF", "carrierName", "Synthetic carrier", "trackingNo", tracking, "version", 0);
    }
    private String login(String account) throws Exception {
        var data = call("login-" + account, "POST", "/auth/login", null, Map.of("account", account, "password", PASSWORD), null, 200);
        String token = data.path("accessToken").asText();
        assertThat(token.isBlank()).isFalse();
        return token;
    }
    private JsonNode call(String name, String method, String path, String token, Object body, String key, int status) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path)).timeout(Duration.ofSeconds(10));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (key != null) builder.header("Idempotency-Key", key);
        if (body != null) builder.header("Content-Type", "application/json");
        var response = http.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(), HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case", name, "status", response.statusCode()));
        assertThat(response.statusCode()).as(name).isEqualTo(status);
        var root = JSON.readTree(response.body());
        assertThat(root.path("code").asText()).as(name + " code").isEqualTo(status < 400 ? "0"
                : Map.of(401, "ERR-004", 403, "ERR-003", 404, "ERR-005", 409, "ERR-006").get(status));
        return root.path("data");
    }
    private int count(String sql) { return jdbc.queryForObject(sql, Integer.class); }
    private void seedCatalogAndStaff() {
        String encoded = passwords.encode(PASSWORD);
        for (long staff : new long[] {STAFF_A, STAFF_B}) {
            jdbc.update("INSERT INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, ?, ?, 'Synthetic staff', 'ACTIVE')",
                    staff, staff == STAFF_A ? "journey_staff_a" : "journey_staff_b", encoded);
            jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'FULFILLMENT_OPERATOR'", staff);
        }
        jdbc.update("INSERT INTO mall_category (id, category_code, name, level, path, status) VALUES (?, 'JOURNEY', 'Synthetic category', 1, '/', 'ENABLED')", CATEGORY);
        jdbc.update("INSERT INTO mall_product (id, product_no, category_id, title, status, created_by, updated_by) VALUES (?, 'JOURNEY-P', ?, 'Synthetic product', 'ON_SALE', ?, ?)", PRODUCT, CATEGORY, STAFF_A, STAFF_A);
        jdbc.update("INSERT INTO mall_sku (id, product_id, sku_code, spec_json, spec_hash, sale_price, status) VALUES (?, ?, 'JOURNEY-S', JSON_OBJECT('color','black'), UNHEX(SHA2('synthetic',256)), 29.90, 'ENABLED')", SKU, PRODUCT);
        jdbc.update("INSERT INTO mall_warehouse (id, warehouse_code, name, status) VALUES (?, 'JOURNEY-A', 'Synthetic A', 'ENABLED'), (?, 'JOURNEY-B', 'Synthetic B', 'ENABLED')", WAREHOUSE_A, WAREHOUSE_B);
        jdbc.update("INSERT INTO mall_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty) VALUES (919020, ?, ?, 2, 0), (919021, ?, ?, 5, 0)", WAREHOUSE_A, SKU, WAREHOUSE_B, SKU);
        jdbc.update("INSERT INTO sys_user_warehouse (user_id, warehouse_id, assigned_by) VALUES (?, ?, ?), (?, ?, ?)", STAFF_A, WAREHOUSE_A, STAFF_A, STAFF_B, WAREHOUSE_B, STAFF_A);
    }
}
