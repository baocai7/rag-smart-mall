package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import java.util.ArrayList;
import java.util.List;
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
class PaymentIT {

    @Autowired private javax.sql.DataSource faultDataSource;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.example.smartmall.trade.infrastructure.JdbcPaymentRepository faultRepository;

    private static final long OWNER_ID = 9_820_000_000_000_001L;
    private static final long OTHER_OWNER_ID = 9_820_000_000_000_002L;
    private static final long ORDER_SUCCESS_ID = 9_820_000_000_000_101L;
    private static final long ORDER_REPLAY_ID = 9_820_000_000_000_102L;
    private static final long ORDER_ATTEMPTS_ID = 9_820_000_000_000_103L;
    private static final long ORDER_ILLEGAL_ID = 9_820_000_000_000_104L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_payment_it")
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
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetState() {
        jdbcTemplate.update("DELETE FROM mall_order_status_log WHERE order_id BETWEEN ? AND ?",
                ORDER_SUCCESS_ID, ORDER_ILLEGAL_ID);
        jdbcTemplate.update("DELETE FROM mall_payment WHERE order_id BETWEEN ? AND ?",
                ORDER_SUCCESS_ID, ORDER_ILLEGAL_ID);
        jdbcTemplate.update("DELETE FROM mall_order WHERE id BETWEEN ? AND ?",
                ORDER_SUCCESS_ID, ORDER_ILLEGAL_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)",
                OWNER_ID, OTHER_OWNER_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?)", OWNER_ID, OTHER_OWNER_ID);
        createUser(OWNER_ID, "payment-owner");
        createUser(OTHER_OWNER_ID, "payment-other");
    }

    @Test
    void requiresAuthenticationPermissionAndIdempotencyKey() throws Exception {
        insertOrder(ORDER_SUCCESS_ID, OWNER_ID, "PENDING_PAYMENT", "99.90");

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:read-own"))
                        .header("Idempotency-Key", "payment-auth-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    @Test
    void successfulPaymentTransitionsOwnedOrderAndCanBeRead() throws Exception {
        insertOrder(ORDER_SUCCESS_ID, OWNER_ID, "PENDING_PAYMENT", "99.90");

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        .header("Idempotency-Key", "payment-success-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(header().string("Location",
                        "/api/v1/orders/" + ORDER_SUCCESS_ID + "/payment"))
                .andExpect(jsonPath("$.data.orderId").value(Long.toString(ORDER_SUCCESS_ID)))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.amount").value("99.90"))
                .andExpect(jsonPath("$.data.responseCode").value("MOCK_SUCCESS"))
                .andExpect(jsonPath("$.data.paidAt").isNotEmpty());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_SUCCESS_ID))
                .isEqualTo("PAID");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT paid_amount FROM mall_order WHERE id = ?", String.class, ORDER_SUCCESS_ID))
                .isEqualTo("99.90");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT version FROM mall_order WHERE id = ?", Integer.class, ORDER_SUCCESS_ID))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order_status_log
                WHERE order_id = ? AND from_status = 'PENDING_PAYMENT'
                  AND to_status = 'PAID' AND accepted = 1
                """, Integer.class, ORDER_SUCCESS_ID)).isEqualTo(1);

        mockMvc.perform(get("/api/v1/orders/{orderId}/payment", ORDER_SUCCESS_ID)
                        .with(customer(OWNER_ID, "order:read-own")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"));

        mockMvc.perform(get("/api/v1/orders/{orderId}/payment", ORDER_SUCCESS_ID)
                        .with(customer(OTHER_OWNER_ID, "order:read-own")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    @Test
    void disconnectAfterPaymentAndOrderWritesRollsBackAndSameKeyCanRecover() throws Exception {
        insertOrder(ORDER_SUCCESS_ID, OWNER_ID, "PENDING_PAYMENT", "99.90");
        var armed = new java.util.concurrent.atomic.AtomicBoolean(true);
        org.mockito.Mockito.doAnswer(call -> {
            if (armed.compareAndSet(true, false)) {
                assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_SUCCESS_ID)).isEqualTo("PAID");
                assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_payment WHERE order_id = ?", Integer.class, ORDER_SUCCESS_ID)).isEqualTo(1);
                com.example.smartmall.test.MySqlTransactionDisconnect.killCurrentTransaction(jdbcTemplate, faultDataSource);
            }
            return call.callRealMethod();
        }).when(faultRepository).insertStatusLog(org.mockito.ArgumentMatchers.any());
        var response = mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own")).header("Idempotency-Key", "payment-disconnect")
                        .contentType(MediaType.APPLICATION_JSON).content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ERR-009"))
                .andExpect(header().string("Retry-After", "1")).andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain("jdbc:mysql", "smart_mall_test", "Communications link", "HikariPool");
        assertThat(armed).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_SUCCESS_ID)).isEqualTo("PENDING_PAYMENT");
        assertThat(jdbcTemplate.queryForObject("SELECT paid_amount FROM mall_order WHERE id = ?", java.math.BigDecimal.class, ORDER_SUCCESS_ID)).isEqualByComparingTo("0");
        assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_order WHERE id = ?", Integer.class, ORDER_SUCCESS_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_payment WHERE order_id = ?", Integer.class, ORDER_SUCCESS_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE order_id = ?", Integer.class, ORDER_SUCCESS_ID)).isZero();
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/payments/mock-pay").with(customer(OWNER_ID, "order:pay-own"))
                            .header("Idempotency-Key", "payment-disconnect").contentType(MediaType.APPLICATION_JSON)
                            .content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                    .andExpect(i == 0 ? status().isCreated() : status().isOk());
        }
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_payment WHERE order_id = ?", Integer.class, ORDER_SUCCESS_ID)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE order_id = ?", Integer.class, ORDER_SUCCESS_ID)).isEqualTo(1);
    }

    @Test
    void sameRequestReplaysAndDifferentPayloadConflicts() throws Exception {
        insertOrder(ORDER_REPLAY_ID, OWNER_ID, "PENDING_PAYMENT", "19.00");

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        .header("Idempotency-Key", "payment-replay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_REPLAY_ID, "FAILED")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("FAILED"));

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        .header("Idempotency-Key", "payment-replay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_REPLAY_ID, "FAILED")))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.data.status").value("FAILED"));

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        .header("Idempotency-Key", "payment-replay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_REPLAY_ID, "CANCELLED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_payment WHERE order_id = ?",
                Integer.class, ORDER_REPLAY_ID)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_REPLAY_ID))
                .isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void failedAndCancelledAttemptsRemainAuditableWithoutPayingOrder() throws Exception {
        insertOrder(ORDER_ATTEMPTS_ID, OWNER_ID, "PENDING_PAYMENT", "49.00");

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        .header("Idempotency-Key", "payment-failed-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_ATTEMPTS_ID, "FAILED")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.paidAt").doesNotExist());

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        .header("Idempotency-Key", "payment-cancelled-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_ATTEMPTS_ID, "CANCELLED")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_payment WHERE order_id = ?",
                Integer.class, ORDER_ATTEMPTS_ID)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_ATTEMPTS_ID))
                .isEqualTo("PENDING_PAYMENT");

        mockMvc.perform(get("/api/v1/orders/{orderId}/payment", ORDER_ATTEMPTS_ID)
                        .with(customer(OWNER_ID, "order:read-own")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    @Test
    void rejectsForeignOrderIllegalStateInvalidResultAndMissingPayment() throws Exception {
        insertOrder(ORDER_ILLEGAL_ID, OWNER_ID, "PAID", "29.00");

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OTHER_OWNER_ID, "order:pay-own"))
                        .header("Idempotency-Key", "payment-foreign-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_ILLEGAL_ID, "SUCCESS")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        .header("Idempotency-Key", "payment-illegal-state-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_ILLEGAL_ID, "SUCCESS")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        .header("Idempotency-Key", "payment-invalid-result-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(ORDER_ILLEGAL_ID, "PROCESSING")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(get("/api/v1/orders/{orderId}/payment", ORDER_ILLEGAL_ID)
                        .with(customer(OWNER_ID, "order:read-own")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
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

    private void insertOrder(long orderId, long userId, String status, String amount) {
        String paidAmount = "PAID".equals(status) ? amount : "0.00";
        jdbcTemplate.update("""
                INSERT INTO mall_order
                  (id, order_no, user_id, status, subtotal, discount_amount,
                   shipping_fee, payable_amount, paid_amount, idempotency_key,
                   request_hash, preview_token_hash, source, paid_at)
                VALUES (?, ?, ?, ?, ?, 0.00, 0.00, ?, ?, ?,
                        UNHEX(SHA2(?, 256)), UNHEX(SHA2(?, 256)), 'WEB',
                        CASE WHEN ? = 'PAID' THEN CURRENT_TIMESTAMP(3) ELSE NULL END)
                """, orderId, "O" + orderId, userId, status, amount, amount, paidAmount,
                "order-payment-it-" + orderId,
                "request-" + orderId, "preview-" + orderId, status);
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

    private String paymentRequest(long orderId, String result) {
        return "{\"orderId\":\"" + Long.toUnsignedString(orderId)
                + "\",\"result\":\"" + result + "\"}";
    }

    private static String base64(String value) {
        return java.util.Base64.getEncoder().encodeToString(
                value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
