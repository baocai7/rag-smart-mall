package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.trade.application.OrderLifecycleService;
import com.example.smartmall.trade.application.OrderTimeoutJob;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = {"smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=1"})
@AutoConfigureMockMvc
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OrderLifecycleIT {

    private static final long OWNER_ID = 9_821_000_000_000_001L;
    private static final long OTHER_OWNER_ID = 9_821_000_000_000_002L;
    private static final long CATEGORY_ID = 9_821_000_000_000_101L;
    private static final long PRODUCT_ID = 9_821_000_000_000_102L;
    private static final long SKU_ID = 9_821_000_000_000_103L;
    private static final long WAREHOUSE_ONE_ID = 9_821_000_000_000_104L;
    private static final long WAREHOUSE_TWO_ID = 9_821_000_000_000_105L;
    private static final long INVENTORY_ONE_ID = 9_821_000_000_000_106L;
    private static final long INVENTORY_TWO_ID = 9_821_000_000_000_107L;
    private static final long ORDER_CANCEL_ID = 9_821_000_000_000_201L;
    private static final long ORDER_CONFIRM_ID = 9_821_000_000_000_202L;
    private static final long ORDER_ILLEGAL_ID = 9_821_000_000_000_203L;
    private static final long ORDER_CANCEL_WINS_ID = 9_821_000_000_000_204L;
    private static final long ORDER_PAYMENT_WINS_ID = 9_821_000_000_000_205L;
    private static final long ORDER_TIMEOUT_ID = 9_821_000_000_000_206L;
    private static final long ORDER_RACE_ID = 9_821_000_000_000_207L;
    private static final String TRACE_ID = "01J00000000000000000000000";
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_order_lifecycle_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        registry.add("springdoc.api-docs.enabled", () -> "false");
        registry.add("smart-mall.trade.order-timeout.enabled", () -> "true");
        registry.add("smart-mall.trade.order-timeout.initial-delay-ms", () -> "3600000");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OrderLifecycleService lifecycleService;

    @Autowired
    private OrderTimeoutJob orderTimeoutJob;

    @BeforeEach
    void resetState() {
        jdbcTemplate.update("DELETE FROM mall_order_status_log WHERE order_id BETWEEN ? AND ?",
                ORDER_CANCEL_ID, ORDER_RACE_ID);
        jdbcTemplate.update("DELETE FROM mall_payment WHERE order_id BETWEEN ? AND ?",
                ORDER_CANCEL_ID, ORDER_RACE_ID);
        jdbcTemplate.update("DELETE FROM mall_inventory_log WHERE order_id BETWEEN ? AND ?",
                ORDER_CANCEL_ID, ORDER_RACE_ID);
        jdbcTemplate.update("DELETE FROM mall_order WHERE id BETWEEN ? AND ?",
                ORDER_CANCEL_ID, ORDER_RACE_ID);
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id IN (?, ?)",
                INVENTORY_ONE_ID, INVENTORY_TWO_ID);
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id IN (?, ?)",
                WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id = ?", SKU_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)",
                OWNER_ID, OTHER_OWNER_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?)", OWNER_ID, OTHER_OWNER_ID);

        createUser(OWNER_ID, "lifecycle-owner");
        createUser(OTHER_OWNER_ID, "lifecycle-other");
        insertCatalogAndInventory();
    }

    @Test
    void requiresAuthenticationAndActionPermissions() throws Exception {
        insertOrder(ORDER_CANCEL_ID, OWNER_ID, "PENDING_PAYMENT", 0);

        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_ID)
                        .with(customer(OWNER_ID, "order:read-own"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        insertOrder(ORDER_CONFIRM_ID, OWNER_ID, "SHIPPED", 0);
        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_CONFIRM_ID)
                        .with(customer(OWNER_ID, "order:cancel-own")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void cancelsPendingOrderAndReleasesEachReservationExactlyOnce() throws Exception {
        insertOrder(ORDER_CANCEL_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        insertReservation(ORDER_CANCEL_ID, WAREHOUSE_ONE_ID, INVENTORY_ONE_ID, 2, 3, 301);
        insertReservation(ORDER_CANCEL_ID, WAREHOUSE_TWO_ID, INVENTORY_TWO_ID, 1, 1, 302);

        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Changed my mind\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.cancelReason").value("Changed my mind"));

        assertThat(orderStatus(ORDER_CANCEL_ID)).isEqualTo("CANCELLED");
        assertThat(inventoryReserved(INVENTORY_ONE_ID)).isEqualTo(1);
        assertThat(inventoryReserved(INVENTORY_TWO_ID)).isZero();
        assertThat(countReleaseLogs(ORDER_CANCEL_ID)).isEqualTo(2);
        assertThat(countStatusLogs(ORDER_CANCEL_ID, "CANCELLED")).isEqualTo(1);

        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Retry must not release again\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.data.cancelReason").value("Changed my mind"));

        assertThat(inventoryReserved(INVENTORY_ONE_ID)).isEqualTo(1);
        assertThat(countReleaseLogs(ORDER_CANCEL_ID)).isEqualTo(2);
        assertThat(countStatusLogs(ORDER_CANCEL_ID, "CANCELLED")).isEqualTo(1);
    }

    @Test
    void confirmsShippedOrderExactlyOnce() throws Exception {
        insertOrder(ORDER_CONFIRM_ID, OWNER_ID, "SHIPPED", 4);

        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_CONFIRM_ID)
                        .with(customer(OWNER_ID, "order:confirm-own")))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.version").value(5))
                .andExpect(jsonPath("$.data.completedAt").isNotEmpty());

        assertThat(orderStatus(ORDER_CONFIRM_ID)).isEqualTo("COMPLETED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT completed_at IS NOT NULL FROM mall_order WHERE id = ?",
                Boolean.class, ORDER_CONFIRM_ID)).isTrue();
        assertThat(countStatusLogs(ORDER_CONFIRM_ID, "COMPLETED")).isEqualTo(1);

        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_CONFIRM_ID)
                        .with(customer(OWNER_ID, "order:confirm-own")))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.data.version").value(5));

        assertThat(countStatusLogs(ORDER_CONFIRM_ID, "COMPLETED")).isEqualTo(1);
    }

    @Test
    void hidesForeignOrdersAndRejectsIllegalStatesAndReasons() throws Exception {
        insertOrder(ORDER_ILLEGAL_ID, OWNER_ID, "PAID", 1);

        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_ILLEGAL_ID)
                        .with(customer(OTHER_OWNER_ID, "order:cancel-own"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_ILLEGAL_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_ILLEGAL_ID)
                        .with(customer(OWNER_ID, "order:confirm-own")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        insertOrder(ORDER_CANCEL_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"" + "x".repeat(256) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    @Test
    void firstCommittedPaymentOrCancellationWinsWithoutInventoryCorruption() throws Exception {
        insertOrder(ORDER_CANCEL_WINS_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        insertReservation(ORDER_CANCEL_WINS_ID, WAREHOUSE_ONE_ID, INVENTORY_ONE_ID, 2, 2, 401);

        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_WINS_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        .header("Idempotency-Key", "lifecycle-cancel-wins")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_CANCEL_WINS_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
        assertThat(orderStatus(ORDER_CANCEL_WINS_ID)).isEqualTo("CANCELLED");
        assertThat(countSuccessfulPayments(ORDER_CANCEL_WINS_ID)).isZero();
        assertThat(inventoryReserved(INVENTORY_ONE_ID)).isZero();

        jdbcTemplate.update("UPDATE mall_inventory SET reserved_qty = 2 WHERE id = ?",
                INVENTORY_ONE_ID);
        insertOrder(ORDER_PAYMENT_WINS_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        insertReservation(ORDER_PAYMENT_WINS_ID, WAREHOUSE_ONE_ID, INVENTORY_ONE_ID, 2, 2, 402);

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        .header("Idempotency-Key", "lifecycle-payment-wins")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_PAYMENT_WINS_ID)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_PAYMENT_WINS_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
        assertThat(orderStatus(ORDER_PAYMENT_WINS_ID)).isEqualTo("PAID");
        assertThat(countSuccessfulPayments(ORDER_PAYMENT_WINS_ID)).isEqualTo(1);
        assertThat(inventoryReserved(INVENTORY_ONE_ID)).isEqualTo(2);
        assertThat(countReleaseLogs(ORDER_PAYMENT_WINS_ID)).isZero();
    }

    @Test
    void cancelsExpiredPendingOrderAsSystemActor() {
        insertOrder(ORDER_TIMEOUT_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        insertReservation(ORDER_TIMEOUT_ID, WAREHOUSE_ONE_ID, INVENTORY_ONE_ID, 2, 2, 403);
        jdbcTemplate.update("""
                UPDATE mall_order
                SET created_at = DATE_SUB(CURRENT_TIMESTAMP(3), INTERVAL 31 MINUTE)
                WHERE id = ?
                """, ORDER_TIMEOUT_ID);

        orderTimeoutJob.cancelExpiredOrders();

        assertThat(orderStatus(ORDER_TIMEOUT_ID)).isEqualTo("CANCELLED");
        assertThat(inventoryReserved(INVENTORY_ONE_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject("""
                SELECT actor_type FROM mall_order_status_log
                WHERE order_id = ? AND to_status = 'CANCELLED'
                """, String.class, ORDER_TIMEOUT_ID)).isEqualTo("SYSTEM");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT actor_user_id IS NULL FROM mall_order_status_log
                WHERE order_id = ? AND to_status = 'CANCELLED'
                """, Boolean.class, ORDER_TIMEOUT_ID)).isTrue();
        assertThat(countReleaseLogs(ORDER_TIMEOUT_ID)).isEqualTo(1);

        assertThat(lifecycleService.expirePending(
                ORDER_TIMEOUT_ID, Instant.now().minus(Duration.ofMinutes(30)))).isFalse();
        assertThat(countReleaseLogs(ORDER_TIMEOUT_ID)).isEqualTo(1);
    }

    @Test
    void realConcurrentPaymentAndTimeoutHaveOneCommittedWinner() throws Exception {
        insertOrder(ORDER_RACE_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        insertReservation(ORDER_RACE_ID, WAREHOUSE_ONE_ID, INVENTORY_ONE_ID, 2, 2, 404);
        jdbcTemplate.update("""
                UPDATE mall_order
                SET created_at = DATE_SUB(CURRENT_TIMESTAMP(3), INTERVAL 31 MINUTE)
                WHERE id = ?
                """, ORDER_RACE_ID);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var timeout = executor.submit(() -> {
                start.await();
                return lifecycleService.expirePending(
                        ORDER_RACE_ID, Instant.now().minus(Duration.ofMinutes(30)));
            });
            var payment = executor.submit(() -> {
                start.await();
                return mockMvc.perform(post("/api/v1/payments/mock-pay")
                                .with(customer(OWNER_ID, "order:pay-own"))
                                .header("Idempotency-Key", "lifecycle-timeout-race")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(paymentRequest(ORDER_RACE_ID)))
                        .andReturn().getResponse().getStatus();
            });
            start.countDown();

            boolean timeoutWon = timeout.get(10, TimeUnit.SECONDS);
            int paymentStatus = payment.get(10, TimeUnit.SECONDS);
            if (timeoutWon) {
                assertThat(paymentStatus).isEqualTo(409);
                assertThat(orderStatus(ORDER_RACE_ID)).isEqualTo("CANCELLED");
                assertThat(countSuccessfulPayments(ORDER_RACE_ID)).isZero();
                assertThat(inventoryReserved(INVENTORY_ONE_ID)).isZero();
            } else {
                assertThat(paymentStatus).isEqualTo(201);
                assertThat(orderStatus(ORDER_RACE_ID)).isEqualTo("PAID");
                assertThat(countSuccessfulPayments(ORDER_RACE_ID)).isEqualTo(1);
                assertThat(inventoryReserved(INVENTORY_ONE_ID)).isEqualTo(2);
                assertThat(countReleaseLogs(ORDER_RACE_ID)).isZero();
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private void createUser(long userId, String username) {
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, '$2a$12$test-only-unused-hash', ?, 'ACTIVE')
                """, userId, username, username);
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, 1, NULL)
                """, userId);
    }

    private void insertCatalogAndInventory() {
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_LIFECYCLE_CATEGORY', 'Lifecycle category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-LIFECYCLE-PRODUCT', ?, 'Lifecycle product',
                        'ON_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status)
                VALUES (?, ?, 'TEST-LIFECYCLE-SKU', JSON_OBJECT('Color', 'Black'),
                        UNHEX(SHA2('lifecycle-sku', 256)), 99.90, 'ENABLED')
                """, SKU_ID, PRODUCT_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES (?, 'TEST-LIFECYCLE-W1', 'Lifecycle warehouse one', 'ENABLED'),
                       (?, 'TEST-LIFECYCLE-W2', 'Lifecycle warehouse two', 'ENABLED')
                """, WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty)
                VALUES (?, ?, ?, 10, 0), (?, ?, ?, 10, 0)
                """, INVENTORY_ONE_ID, WAREHOUSE_ONE_ID, SKU_ID,
                INVENTORY_TWO_ID, WAREHOUSE_TWO_ID, SKU_ID);
    }

    private void insertOrder(long orderId, long userId, String status, int version) {
        boolean paid = !"PENDING_PAYMENT".equals(status) && !"CANCELLED".equals(status);
        jdbcTemplate.update("""
                INSERT INTO mall_order
                  (id, order_no, user_id, status, subtotal, discount_amount,
                   shipping_fee, payable_amount, paid_amount, idempotency_key,
                   request_hash, preview_token_hash, source, paid_at, version)
                VALUES (?, ?, ?, ?, 99.90, 0.00, 0.00, 99.90, ?, ?,
                        UNHEX(SHA2(?, 256)), UNHEX(SHA2(?, 256)), 'WEB',
                        CASE WHEN ? THEN CURRENT_TIMESTAMP(3) ELSE NULL END, ?)
                """, orderId, "O" + orderId, userId, status, paid ? "99.90" : "0.00",
                "lifecycle-order-" + orderId, "request-" + orderId,
                "preview-" + orderId, paid, version);
    }

    private void insertReservation(
            long orderId,
            long warehouseId,
            long inventoryId,
            int orderQuantity,
            int totalReserved,
            long logSuffix) {
        jdbcTemplate.update("UPDATE mall_inventory SET reserved_qty = ? WHERE id = ?",
                totalReserved, inventoryId);
        jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'RESERVE', ?, 0, ?, 10, 10, 0, ?,
                        'Lifecycle test reservation', ?, ?)
                """, 9_821_000_000_001_000L + logSuffix, warehouseId, SKU_ID, orderId,
                "TEST-RESERVE-" + logSuffix, orderQuantity, orderQuantity, OWNER_ID, TRACE_ID);
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor customer(
            long userId,
            String... permissions) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
        for (String permission : permissions) {
            authorities.add(new SimpleGrantedAuthority(permission));
        }
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(userId)))
                .authorities(authorities);
    }

    private String orderStatus(long orderId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM mall_order WHERE id = ?", String.class, orderId);
    }

    private int inventoryReserved(long inventoryId) {
        return jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE id = ?", Integer.class, inventoryId);
    }

    private int countReleaseLogs(long orderId) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE order_id = ? AND biz_type = 'RELEASE'
                """, Integer.class, orderId);
    }

    private int countStatusLogs(long orderId, String status) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order_status_log
                WHERE order_id = ? AND to_status = ? AND accepted = 1
                """, Integer.class, orderId, status);
    }

    private int countSuccessfulPayments(long orderId) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_payment
                WHERE order_id = ? AND status = 'SUCCESS'
                """, Integer.class, orderId);
    }

    private String paymentRequest(long orderId) {
        return "{\"orderId\":\"" + Long.toUnsignedString(orderId)
                + "\",\"result\":\"SUCCESS\"}";
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
