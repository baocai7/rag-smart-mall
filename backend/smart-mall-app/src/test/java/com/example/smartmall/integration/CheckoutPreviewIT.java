package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.auth.domain.SensitiveTextProtector;
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
import com.example.smartmall.trade.application.CheckoutPreviewService;
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CheckoutPreviewIT {

    private static final long OWNER_ID = 9_810_000_000_000_001L;
    private static final long OTHER_OWNER_ID = 9_810_000_000_000_002L;
    private static final long OPERATOR_ID = 9_810_000_000_000_003L;
    private static final long CATEGORY_ID = 9_810_000_000_000_010L;
    private static final long ATTRIBUTE_ID = 9_810_000_000_000_011L;
    private static final long PRODUCT_ID = 9_810_000_000_000_020L;
    private static final long OFF_SALE_PRODUCT_ID = 9_810_000_000_000_021L;
    private static final long SKU_VALID_ID = 9_810_000_000_000_030L;
    private static final long SKU_DISABLED_ID = 9_810_000_000_000_031L;
    private static final long SKU_OUT_OF_STOCK_ID = 9_810_000_000_000_032L;
    private static final long SKU_LIMITED_ID = 9_810_000_000_000_033L;
    private static final long SKU_OFF_SALE_ID = 9_810_000_000_000_034L;
    private static final long FILE_ID = 9_810_000_000_000_040L;
    private static final long MEDIA_ID = 9_810_000_000_000_041L;
    private static final long WAREHOUSE_ID = 9_810_000_000_000_050L;
    private static final long CART_ID = 9_810_000_000_000_060L;
    private static final long ADDRESS_ID = 9_810_000_000_000_070L;
    private static final long OTHER_ADDRESS_ID = 9_810_000_000_000_071L;
    private static final long CUSTOMER_ROLE_ID = 1L;
    private static final long PRODUCT_OPERATOR_ROLE_ID = 3L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_checkout_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>(
            DockerImageName.parse("redis:7.2.14-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        registry.add("smart-mall.trade.checkout-preview.ttl", () -> "5m");
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CheckoutPreviewService checkoutPreviewService;

    @Autowired
    private CheckoutPreviewStore checkoutPreviewStore;

    @Autowired
    private SensitiveTextProtector sensitiveTextProtector;

    @BeforeEach
    void resetState() {
        clearCaches();
        deleteTestData();
        createUser(OWNER_ID, "checkout_owner", CUSTOMER_ROLE_ID);
        createUser(OTHER_OWNER_ID, "checkout_other", CUSTOMER_ROLE_ID);
        createUser(OPERATOR_ID, "checkout_operator", PRODUCT_OPERATOR_ROLE_ID);
        insertCatalogFixtures();
        insertAddress(ADDRESS_ID, OWNER_ID, true);
        insertAddress(OTHER_ADDRESS_ID, OTHER_OWNER_ID, true);
    }

    @Test
    @Order(1)
    void checkoutPreviewRequiresAuthenticationAndOrderCreateAuthority() throws Exception {
        mockMvc.perform(post("/api/v1/checkout-previews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(operator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    @Order(2)
    void createsReadyPreviewWithTokenAndStoresSnapshotInRedis() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 2, true);

        MvcResult result = mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ready").value(true))
                .andExpect(jsonPath("$.data.addressId").value(Long.toString(ADDRESS_ID)))
                .andExpect(jsonPath("$.data.goodsAmount").value("179.80"))
                .andExpect(jsonPath("$.data.freightAmount").value("0.00"))
                .andExpect(jsonPath("$.data.payAmount").value("179.80"))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].skuId").value(Long.toString(SKU_VALID_ID)))
                .andExpect(jsonPath("$.data.items[0].quantity").value(2))
                .andExpect(jsonPath("$.data.invalidLines.length()").value(0))
                .andExpect(jsonPath("$.data.previewToken").isNotEmpty())
                .andExpect(jsonPath("$.data.expiresAt").isNotEmpty())
                .andReturn();

        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
        String token = data.path("previewToken").asText();
        CheckoutPreviewSnapshot snapshot = checkoutPreviewService.requireValid(OWNER_ID, token);
        assertThat(snapshot.userId()).isEqualTo(OWNER_ID);
        assertThat(snapshot.addressId()).isEqualTo(ADDRESS_ID);
        assertThat(snapshot.items()).hasSize(1);
        assertThat(snapshot.payAmount().toPlainString()).isEqualTo("179.80");
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("smart-mall:checkout-preview", "receiver_cipher");
        Set<String> previewKeys = redisTemplate.keys("smart-mall:checkout-preview:v1:*");
        assertThat(previewKeys).hasSize(1);
        String previewKey = previewKeys.iterator().next();
        assertThat(previewKey).doesNotContain(token);
        assertThat(redisTemplate.getExpire(previewKey, TimeUnit.SECONDS))
                .isBetween(1L, Duration.ofMinutes(5).toSeconds());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?",
                Integer.class,
                OWNER_ID)).isZero();
    }

    @Test
    @Order(3)
    void rejectsMissingAddressEmptySelectionAndUnknownFields() throws Exception {
        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        insertSelectedCartLine(SKU_VALID_ID, 1, true);

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(9_899_999_999_999_999L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(OTHER_ADDRESS_ID)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":\"" + ADDRESS_ID + "\",\"payAmount\":\"1.00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-002"));
    }

    @Test
    @Order(4)
    void returnsNotReadyWhenSelectedLinesAreInvalidAndDoesNotIssueToken() throws Exception {
        insertSelectedCartLines(List.of(
                new CartItemFixture(SKU_DISABLED_ID, 1),
                new CartItemFixture(SKU_OUT_OF_STOCK_ID, 1),
                new CartItemFixture(SKU_LIMITED_ID, 6),
                new CartItemFixture(SKU_OFF_SALE_ID, 1)));

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ready").value(false))
                .andExpect(jsonPath("$.data.previewToken").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.invalidLines.length()").value(4))
                .andExpect(jsonPath("$.data.invalidLines[*].code").value(
                        org.hamcrest.Matchers.containsInAnyOrder(
                                "SKU_DISABLED",
                                "OUT_OF_STOCK",
                                "INSUFFICIENT_STOCK",
                                "PRODUCT_OFF_SALE")));

        assertThat(redisTemplate.keys("smart-mall:checkout-preview:v1:*")).isNullOrEmpty();
    }

    @Test
    @Order(5)
    void requireValidRejectsForeignBlankOrExpiredTokens() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        MvcResult result = mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("previewToken").asText();

        assertThat(checkoutPreviewService.requireValid(OWNER_ID, token).addressId())
                .isEqualTo(ADDRESS_ID);

        CheckoutPreviewSnapshot snapshot = checkoutPreviewService.requireValid(OWNER_ID, token);
        checkoutPreviewStore.save("short-lived-preview", snapshot, Duration.ofMillis(1));
        Thread.sleep(50L);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> checkoutPreviewService.requireValid(OTHER_OWNER_ID, token))
                .hasMessageContaining("Checkout preview");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> checkoutPreviewService.requireValid(OWNER_ID, " "))
                .hasMessageContaining("Checkout preview");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> checkoutPreviewService.requireValid(
                                OWNER_ID, "short-lived-preview"))
                .hasMessageContaining("Checkout preview");
    }

    @Test
    @Order(6)
    void createsOrderAndReplaysSameIdempotentRequestAfterPreviewIsConsumed() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 2, true);
        String previewToken = createPreviewToken();

        MvcResult first = mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "deliver after 6pm")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andReturn();
        String orderNo = objectMapper.readTree(first.getResponse().getContentAsByteArray())
                .path("data").path("orderNo").asText();
        jdbcTemplate.update("UPDATE sys_user_address SET detail_cipher = ? WHERE id = ?",
                sensitiveTextProtector.protect(
                        SensitiveTextPurpose.ADDRESS_DETAIL, "Changed after order"), ADDRESS_ID);

        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "deliver after 6pm")))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.data.orderNo").value(orderNo))
                .andExpect(jsonPath("$.data.addressSnapshot.detail").value("No. 1 Checkout Road"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class,
                SKU_VALID_ID)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM ops_outbox_event
                WHERE aggregate_type = 'ORDER' AND event_type = 'ORDER_CREATED'
                """, Integer.class)).isEqualTo(1);
    }

    @Test
    @Order(7)
    void rejectsReuseOfIdempotencyKeyWithDifferentRequestHash() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        String previewToken = createPreviewToken();
        String request = orderRequest(previewToken, ADDRESS_ID, "first remark");

        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "different remark")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isEqualTo(1);
    }

    @Test
    @Order(8)
    void rechecksStockAndRollsBackAllReservationsWhenOneSkuBecomesUnavailable() throws Exception {
        insertSelectedCartLines(List.of(
                new CartItemFixture(SKU_VALID_ID, 2),
                new CartItemFixture(SKU_LIMITED_ID, 2)));
        String previewToken = createPreviewToken();
        jdbcTemplate.update("UPDATE mall_inventory SET on_hand_qty = 1 WHERE sku_id = ?", SKU_LIMITED_ID);

        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-stock-rollback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class,
                SKU_VALID_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class,
                SKU_LIMITED_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type = 'ORDER'",
                Integer.class)).isZero();
    }

    @Test
    @Order(9)
    void rejectsAddressChangedAfterPreviewBeforeCreatingOrder() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        String previewToken = createPreviewToken();
        jdbcTemplate.update("UPDATE sys_user_address SET detail_cipher = ? WHERE id = ?",
                "changed-after-preview".getBytes(StandardCharsets.UTF_8), ADDRESS_ID);

        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-address-revision")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isZero();
    }

    @Test
    @Order(10)
    void listsAndReadsOnlyOwnedOrdersWithStatusFiltering() throws Exception {
        mockMvc.perform(get("/api/v1/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));
        mockMvc.perform(get("/api/v1/orders").with(customerCreateOnly(OWNER_ID)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        String previewToken = createPreviewToken();
        MvcResult created = mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-query-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "query order")))
                .andExpect(status().isCreated())
                .andReturn();
        String orderId = objectMapper.readTree(created.getResponse().getContentAsByteArray())
                .path("data").path("id").asText();

        mockMvc.perform(get("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(orderId))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.totalPages").value(1));

        mockMvc.perform(get("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .param("status", "PAID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.totalPages").value(0));

        mockMvc.perform(get("/api/v1/orders/{orderId}", orderId)
                        .with(customer(OWNER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(orderId))
                .andExpect(jsonPath("$.data.addressSnapshot.detail").value("No. 1 Checkout Road"))
                .andExpect(jsonPath("$.data.timeline[0].status").value("PENDING_PAYMENT"));

        mockMvc.perform(get("/api/v1/orders/{orderId}", orderId)
                        .with(customer(OTHER_OWNER_ID)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(get("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .param("status", "NOT_A_STATUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    @Test
    @Order(99)
    void returnsServiceUnavailableWhenRedisCannotStorePreview() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        REDIS.stop();

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ERR-009"));
    }

    private String createPreviewToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ready").value(true))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("previewToken").asText();
    }

    private String orderRequest(String previewToken, long addressId, String remark) throws Exception {
        Map<String, String> body = new java.util.LinkedHashMap<>();
        body.put("previewToken", previewToken);
        body.put("addressId", Long.toUnsignedString(addressId));
        if (remark != null) {
            body.put("remark", remark);
        }
        return objectMapper.writeValueAsString(body);
    }

    private void insertCatalogFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_CHECKOUT_CATEGORY', 'Checkout category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, status)
                VALUES (?, 'TEST_CHECKOUT_COLOR', 'Color', 'TEXT', 'ENABLED')
                """, ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES
                  (?, 'TEST-CHK-ON', ?, 'Checkout product', 'ON_SALE', ?, ?),
                  (?, 'TEST-CHK-OFF', ?, 'Off-sale checkout product', 'OFF_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID,
                OFF_SALE_PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order)
                VALUES
                  (?, ?, 'TEST-CHK-VALID', JSON_OBJECT('Color', 'Black'),
                   UNHEX(SHA2('chk-valid', 256)), 89.90, 'ENABLED', 10),
                  (?, ?, 'TEST-CHK-DISABLED', JSON_OBJECT('Color', 'Gray'),
                   UNHEX(SHA2('chk-disabled', 256)), 39.00, 'DISABLED', 20),
                  (?, ?, 'TEST-CHK-OUT', JSON_OBJECT('Color', 'Red'),
                   UNHEX(SHA2('chk-out', 256)), 29.00, 'ENABLED', 30),
                  (?, ?, 'TEST-CHK-LIMITED', JSON_OBJECT('Color', 'Blue'),
                   UNHEX(SHA2('chk-limited', 256)), 49.00, 'ENABLED', 40),
                  (?, ?, 'TEST-CHK-OFF-SALE', JSON_OBJECT('Color', 'White'),
                   UNHEX(SHA2('chk-off-sale', 256)), 19.00, 'ENABLED', 50)
                """, SKU_VALID_ID, PRODUCT_ID,
                SKU_DISABLED_ID, PRODUCT_ID,
                SKU_OUT_OF_STOCK_ID, PRODUCT_ID,
                SKU_LIMITED_ID, PRODUCT_ID,
                SKU_OFF_SALE_ID, OFF_SALE_PRODUCT_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku_spec (sku_id, attribute_id, value_text, sort_order)
                VALUES (?, ?, 'Black', 10), (?, ?, 'Gray', 10),
                       (?, ?, 'Red', 10), (?, ?, 'Blue', 10), (?, ?, 'White', 10)
                """, SKU_VALID_ID, ATTRIBUTE_ID,
                SKU_DISABLED_ID, ATTRIBUTE_ID,
                SKU_OUT_OF_STOCK_ID, ATTRIBUTE_ID,
                SKU_LIMITED_ID, ATTRIBUTE_ID,
                SKU_OFF_SALE_ID, ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-checkout-it', 'private/checkout/cover.jpg', 'cover.jpg',
                        'image/jpeg', 128, UNHEX(SHA2('checkout-cover', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, FILE_ID, OWNER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order)
                VALUES (?, ?, ?, 'IMAGE', 1, 10)
                """, MEDIA_ID, PRODUCT_ID, FILE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES (?, 'TEST_CHK_WH', 'Checkout warehouse', 'ENABLED')
                """, WAREHOUSE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty)
                VALUES (?, ?, ?, 120, 0), (?, ?, ?, 10, 0),
                       (?, ?, ?, 0, 0), (?, ?, ?, 5, 0), (?, ?, ?, 10, 0)
                """, 9_810_000_000_000_080L, WAREHOUSE_ID, SKU_VALID_ID,
                9_810_000_000_000_081L, WAREHOUSE_ID, SKU_DISABLED_ID,
                9_810_000_000_000_082L, WAREHOUSE_ID, SKU_OUT_OF_STOCK_ID,
                9_810_000_000_000_083L, WAREHOUSE_ID, SKU_LIMITED_ID,
                9_810_000_000_000_084L, WAREHOUSE_ID, SKU_OFF_SALE_ID);
    }

    private void insertSelectedCartLine(long skuId, int quantity, boolean selected) {
        jdbcTemplate.update("""
                INSERT INTO mall_cart (id, user_id, status)
                VALUES (?, ?, 'ACTIVE')
                """, CART_ID, OWNER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected)
                VALUES (?, ?, ?, ?, ?)
                """, 9_810_000_000_000_090L, CART_ID, skuId, quantity, selected ? 1 : 0);
    }

    private void insertSelectedCartLines(List<CartItemFixture> items) {
        jdbcTemplate.update("""
                INSERT INTO mall_cart (id, user_id, status)
                VALUES (?, ?, 'ACTIVE')
                """, CART_ID, OWNER_ID);
        long itemId = 9_810_000_000_000_090L;
        for (CartItemFixture item : items) {
            jdbcTemplate.update("""
                    INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected)
                    VALUES (?, ?, ?, ?, 1)
                    """, itemId++, CART_ID, item.skuId(), item.quantity());
        }
    }

    private void insertAddress(long addressId, long userId, boolean isDefault) {
        byte[] receiverCipher = sensitiveTextProtector.protect(
                SensitiveTextPurpose.ADDRESS_RECEIVER, "Checkout User");
        byte[] phoneCipher = sensitiveTextProtector.protect(
                SensitiveTextPurpose.ADDRESS_PHONE, "13800138000");
        byte[] detailCipher = sensitiveTextProtector.protect(
                SensitiveTextPurpose.ADDRESS_DETAIL, "No. 1 Checkout Road");
        byte[] hash = new byte[32];
        jdbcTemplate.update("""
                INSERT INTO sys_user_address
                  (id, user_id, receiver_cipher, phone_cipher, phone_hash,
                   province_code, city_code, district_code, detail_cipher, is_default)
                VALUES (?, ?, ?, ?, ?, '110000', '110100', '110105', ?, ?)
                """, addressId, userId, receiverCipher, phoneCipher, hash,
                detailCipher, isDefault ? 1 : 0);
    }

    private String previewRequest(long addressId) {
        return "{\"addressId\":\"" + Long.toUnsignedString(addressId) + "\"}";
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor customer(long userId) {
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(userId)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        new SimpleGrantedAuthority("order:create"),
                        new SimpleGrantedAuthority("order:read-own"));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor operator() {
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(OPERATOR_ID)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_PRODUCT_OPERATOR"),
                        new SimpleGrantedAuthority("catalog:manage"));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor customerCreateOnly(
            long userId) {
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(userId)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        new SimpleGrantedAuthority("order:create"));
    }

    private void createUser(long userId, String username, long roleId) {
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, '$2a$12$test-only-unused-hash', ?, 'ACTIVE')
                """, userId, username, username);
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, ?, NULL)
                """, userId, roleId);
    }

    private void clearCaches() {
        Set<String> rbac = redisTemplate.keys("smart-mall:rbac:*");
        if (rbac != null && !rbac.isEmpty()) {
            redisTemplate.delete(rbac);
        }
        Set<String> previews = redisTemplate.keys("smart-mall:checkout-preview:v1:*");
        if (previews != null && !previews.isEmpty()) {
            redisTemplate.delete(previews);
        }
    }

    private void deleteTestData() {
        List<Long> orderIds = jdbcTemplate.queryForList(
                "SELECT id FROM mall_order WHERE user_id IN (?, ?)", Long.class,
                OWNER_ID, OTHER_OWNER_ID);
        for (long orderId : orderIds) {
            jdbcTemplate.update(
                    "DELETE FROM ops_outbox_event WHERE aggregate_type = 'ORDER' AND aggregate_id = ?",
                    orderId);
            jdbcTemplate.update("DELETE FROM mall_inventory_log WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM mall_order_status_log WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM mall_order_item WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM mall_order_address WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM mall_order WHERE id = ?", orderId);
        }
        jdbcTemplate.update("DELETE FROM mall_cart_item WHERE cart_id = ?", CART_ID);
        jdbcTemplate.update("DELETE FROM mall_cart WHERE user_id IN (?, ?)", OWNER_ID, OTHER_OWNER_ID);
        jdbcTemplate.update("DELETE FROM sys_user_address WHERE id IN (?, ?)",
                ADDRESS_ID, OTHER_ADDRESS_ID);
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE warehouse_id = ?", WAREHOUSE_ID);
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id = ?", WAREHOUSE_ID);
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = ?", MEDIA_ID);
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id IN (?, ?)",
                SKU_VALID_ID, SKU_DISABLED_ID);
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id IN (?, ?, ?)",
                SKU_OUT_OF_STOCK_ID, SKU_LIMITED_ID, SKU_OFF_SALE_ID);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id IN (?, ?, ?, ?, ?)",
                SKU_VALID_ID, SKU_DISABLED_ID, SKU_OUT_OF_STOCK_ID,
                SKU_LIMITED_ID, SKU_OFF_SALE_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id IN (?, ?)",
                PRODUCT_ID, OFF_SALE_PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE id = ?", ATTRIBUTE_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        for (long userId : List.of(OWNER_ID, OTHER_OWNER_ID, OPERATOR_ID)) {
            jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", userId);
        }
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private record CartItemFixture(long skuId, int quantity) {
    }
}
