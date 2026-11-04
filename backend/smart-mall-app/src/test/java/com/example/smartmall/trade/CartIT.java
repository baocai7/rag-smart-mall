package com.example.smartmall.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.trade.application.CartService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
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
class CartIT {

    private static final long OWNER_ID = 9_800_000_000_000_001L;
    private static final long OTHER_OWNER_ID = 9_800_000_000_000_002L;
    private static final long OPERATOR_ID = 9_800_000_000_000_003L;
    private static final long CATEGORY_ID = 9_800_000_000_000_010L;
    private static final long ATTRIBUTE_ID = 9_800_000_000_000_011L;
    private static final long PRODUCT_ID = 9_800_000_000_000_020L;
    private static final long OFF_SALE_PRODUCT_ID = 9_800_000_000_000_021L;
    private static final long SKU_VALID_ID = 9_800_000_000_000_030L;
    private static final long SKU_DISABLED_ID = 9_800_000_000_000_031L;
    private static final long SKU_OUT_OF_STOCK_ID = 9_800_000_000_000_032L;
    private static final long SKU_LIMITED_ID = 9_800_000_000_000_033L;
    private static final long SKU_OFF_SALE_ID = 9_800_000_000_000_034L;
    private static final long FILE_ID = 9_800_000_000_000_040L;
    private static final long MEDIA_ID = 9_800_000_000_000_041L;
    private static final long WAREHOUSE_ID = 9_800_000_000_000_050L;
    private static final long CART_ID = 9_800_000_000_000_060L;
    private static final long CUSTOMER_ROLE_ID = 1L;
    private static final long PRODUCT_OPERATOR_ROLE_ID = 3L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_cart_it")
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
    private CartService cartService;

    @BeforeEach
    void resetState() {
        clearRbacCache();
        deleteTestData();
        createUser(OWNER_ID, "cart_owner", CUSTOMER_ROLE_ID);
        createUser(OTHER_OWNER_ID, "cart_other", CUSTOMER_ROLE_ID);
        createUser(OPERATOR_ID, "cart_operator", PRODUCT_OPERATOR_ROLE_ID);
        insertCatalogFixtures();
    }

    @Test
    void cartEndpointsRequireAuthenticationAndCustomerCartPermission() throws Exception {
        mockMvc.perform(get("/api/v1/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(post("/api/v1/cart/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addRequest(SKU_VALID_ID, 1)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(get("/api/v1/cart")
                        .with(operator()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        mockMvc.perform(patch("/api/v1/cart/items/{skuId}", SKU_VALID_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(delete("/api/v1/cart/items/{skuId}", SKU_VALID_ID)
                        .with(operator()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void emptyCartReadDoesNotCreateDatabaseRows() throws Exception {
        mockMvc.perform(get("/api/v1/cart")
                        .with(customer(OWNER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.summary.lineCount").value(0))
                .andExpect(jsonPath("$.data.summary.totalQuantity").value(0))
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("0.00"))
                .andExpect(jsonPath("$.data.summary.hasInvalidSelectedItems").value(false));

        assertThat(count("SELECT COUNT(*) FROM mall_cart WHERE user_id = ?", OWNER_ID)).isZero();
    }

    @Test
    void addsAndMergesSellableSkuOnlyInCurrentUsersCart() throws Exception {
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 2))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION,
                        "/api/v1/cart/items/" + SKU_VALID_ID))
                .andExpect(jsonPath("$.data.items[0].skuId").value(Long.toString(SKU_VALID_ID)))
                .andExpect(jsonPath("$.data.items[0].quantity").value(2))
                .andExpect(jsonPath("$.data.items[0].currentPrice").value("89.90"))
                .andExpect(jsonPath("$.data.items[0].availableQuantity").value(120))
                .andExpect(jsonPath("$.data.items[0].validity").value("VALID"))
                .andExpect(jsonPath("$.data.items[0].specs.Color").value("Black"))
                .andExpect(jsonPath("$.data.items[0].cover").value(
                        "/api/v1/files/" + FILE_ID + "/content"));

        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].quantity").value(5))
                .andExpect(jsonPath("$.data.summary.totalQuantity").value(5))
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("449.50"));

        assertThat(count("SELECT COUNT(*) FROM mall_cart WHERE user_id = ?", OWNER_ID)).isEqualTo(1);
        assertThat(count("""
                SELECT COUNT(*) FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ?
                """, OWNER_ID, SKU_VALID_ID)).isEqualTo(1);

        mockMvc.perform(get("/api/v1/cart")
                        .with(customer(OTHER_OWNER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void addRejectsInvalidQuantityUnavailableSkuAndMissingSku() throws Exception {
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 0))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(postItem(OWNER_ID, 9_899_999_999_999_999L, 1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        for (long skuId : List.of(
                SKU_DISABLED_ID, SKU_OUT_OF_STOCK_ID, SKU_OFF_SALE_ID)) {
            mockMvc.perform(postItem(OWNER_ID, skuId, 1))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("ERR-006"));
        }

        mockMvc.perform(postItem(OWNER_ID, SKU_LIMITED_ID, 6))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(count("SELECT COUNT(*) FROM mall_cart WHERE user_id = ?", OWNER_ID)).isZero();
    }

    @Test
    void addEnforcesCombinedQuantityLimit() throws Exception {
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 99))
                .andExpect(status().isCreated());

        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 1))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));

        assertThat(jdbcTemplate.queryForObject("""
                SELECT ci.quantity FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ?
                """, Integer.class, OWNER_ID, SKU_VALID_ID)).isEqualTo(99);
    }

    @Test
    void concurrentAddsCreateOneActiveCartAndMergeOneSkuLine() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> addAfterBarrier(ready, start));
            Future<?> second = executor.submit(() -> addAfterBarrier(ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(count("SELECT COUNT(*) FROM mall_cart WHERE user_id = ?", OWNER_ID)).isEqualTo(1);
        assertThat(count("""
                SELECT COUNT(*) FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ? AND ci.quantity = 2
                """, OWNER_ID, SKU_VALID_ID)).isEqualTo(1);
    }

    @Test
    void readRevalidatesPriceStockAndEachInvalidReason() throws Exception {
        insertCartWithAllStates();
        jdbcTemplate.update("UPDATE mall_sku SET sale_price = 79.50 WHERE id = ?", SKU_VALID_ID);

        MvcResult result = mockMvc.perform(get("/api/v1/cart")
                        .with(customer(OWNER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.lineCount").value(5))
                .andExpect(jsonPath("$.data.summary.totalQuantity").value(11))
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("159.00"))
                .andExpect(jsonPath("$.data.summary.hasInvalidSelectedItems").value(true))
                .andReturn();

        JsonNode items = objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("items");
        assertLine(items, SKU_VALID_ID, "VALID", "79.50", 120);
        assertLine(items, SKU_LIMITED_ID, "INSUFFICIENT_STOCK", "49.00", 5);
        assertLine(items, SKU_DISABLED_ID, "SKU_DISABLED", "39.00", 10);
        assertLine(items, SKU_OUT_OF_STOCK_ID, "OUT_OF_STOCK", "29.00", 0);
        assertLine(items, SKU_OFF_SALE_ID, "PRODUCT_OFF_SALE", "19.00", 10);
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("smart-mall-cart-it", "private/cart/");
    }

    @Test
    void updatesQuantityAndSelectionWithServerRecalculatedSummary() throws Exception {
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 2))
                .andExpect(status().isCreated());

        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID,
                        "{\"quantity\":3,\"selected\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].quantity").value(3))
                .andExpect(jsonPath("$.data.items[0].selected").value(false))
                .andExpect(jsonPath("$.data.summary.totalQuantity").value(3))
                .andExpect(jsonPath("$.data.summary.selectedQuantity").value(0))
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("0.00"));

        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID,
                        "{\"selected\":true,\"selectedAmount\":\"0.01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-002"));

        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID, "{\"selected\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].selected").value(true))
                .andExpect(jsonPath("$.data.summary.selectedQuantity").value(3))
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("269.70"));
    }

    @Test
    void updateRejectsInvalidPayloadUnavailableStateAndForeignOwnership() throws Exception {
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 2))
                .andExpect(status().isCreated());

        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID, "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID, "{\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(patchItem(OTHER_OWNER_ID, SKU_VALID_ID, "{\"quantity\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        jdbcTemplate.update("""
                UPDATE mall_inventory
                SET reserved_qty = 119
                WHERE warehouse_id = ? AND sku_id = ?
                """, WAREHOUSE_ID, SKU_VALID_ID);
        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID, "{\"quantity\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(jdbcTemplate.queryForObject("""
                SELECT ci.quantity FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ?
                """, Integer.class, OWNER_ID, SKU_VALID_ID)).isEqualTo(2);
    }

    @Test
    void invalidLinesRemainUntilExplicitlyDeletedAndCannotBeSelected() throws Exception {
        insertCartWithAllStates();

        mockMvc.perform(patchItem(OWNER_ID, SKU_DISABLED_ID, "{\"selected\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.lineCount").value(5))
                .andExpect(jsonPath("$.data.summary.hasInvalidSelectedItems").value(true));

        mockMvc.perform(patchItem(OWNER_ID, SKU_DISABLED_ID, "{\"selected\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        mockMvc.perform(patchItem(OWNER_ID, SKU_DISABLED_ID, "{\"quantity\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(count("""
                SELECT COUNT(*) FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ? AND ci.selected = 0
                """, OWNER_ID, SKU_DISABLED_ID)).isEqualTo(1);
    }

    @Test
    void deletesOnlyCurrentUsersLineAndReturnsRecalculatedCart() throws Exception {
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 2))
                .andExpect(status().isCreated());

        mockMvc.perform(deleteItem(OTHER_OWNER_ID, SKU_VALID_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(deleteItem(OWNER_ID, SKU_VALID_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.summary.lineCount").value(0))
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("0.00"));

        mockMvc.perform(deleteItem(OWNER_ID, SKU_VALID_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        assertThat(count("""
                SELECT COUNT(*) FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ?
                """, OWNER_ID, SKU_VALID_ID)).isZero();
    }

    private void insertCatalogFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_CART_CATEGORY', 'Cart category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, status)
                VALUES (?, 'TEST_CART_COLOR', 'Color', 'TEXT', 'ENABLED')
                """, ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES
                  (?, 'TEST-CART-ON', ?, 'Current cart product', 'ON_SALE', ?, ?),
                  (?, 'TEST-CART-OFF', ?, 'Off-sale cart product', 'OFF_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID,
                OFF_SALE_PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order)
                VALUES
                  (?, ?, 'TEST-CART-VALID', JSON_OBJECT('Color', 'Black'),
                   UNHEX(SHA2('cart-valid', 256)), 89.90, 'ENABLED', 10),
                  (?, ?, 'TEST-CART-DISABLED', JSON_OBJECT('Color', 'Gray'),
                   UNHEX(SHA2('cart-disabled', 256)), 39.00, 'DISABLED', 20),
                  (?, ?, 'TEST-CART-OUT', JSON_OBJECT('Color', 'White'),
                   UNHEX(SHA2('cart-out', 256)), 29.00, 'ENABLED', 30),
                  (?, ?, 'TEST-CART-LIMITED', JSON_OBJECT('Color', 'Blue'),
                   UNHEX(SHA2('cart-limited', 256)), 49.00, 'ENABLED', 40),
                  (?, ?, 'TEST-CART-OFF-SALE', JSON_OBJECT('Color', 'Red'),
                   UNHEX(SHA2('cart-off-sale', 256)), 19.00, 'ENABLED', 10)
                """, SKU_VALID_ID, PRODUCT_ID,
                SKU_DISABLED_ID, PRODUCT_ID,
                SKU_OUT_OF_STOCK_ID, PRODUCT_ID,
                SKU_LIMITED_ID, PRODUCT_ID,
                SKU_OFF_SALE_ID, OFF_SALE_PRODUCT_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku_spec
                  (sku_id, attribute_id, value_text, sort_order)
                VALUES
                  (?, ?, 'Black', 10),
                  (?, ?, 'Gray', 10),
                  (?, ?, 'White', 10),
                  (?, ?, 'Blue', 10),
                  (?, ?, 'Red', 10)
                """, SKU_VALID_ID, ATTRIBUTE_ID,
                SKU_DISABLED_ID, ATTRIBUTE_ID,
                SKU_OUT_OF_STOCK_ID, ATTRIBUTE_ID,
                SKU_LIMITED_ID, ATTRIBUTE_ID,
                SKU_OFF_SALE_ID, ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-cart-it', 'private/cart/cover.jpg', 'cover.jpg',
                        'image/jpeg', 128, UNHEX(SHA2('cart-cover', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, FILE_ID, OWNER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order)
                VALUES (?, ?, ?, 'IMAGE', 1, 10)
                """, MEDIA_ID, PRODUCT_ID, FILE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse
                  (id, warehouse_code, name, status)
                VALUES (?, 'TEST_CART_WH', 'Cart warehouse', 'ENABLED')
                """, WAREHOUSE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty)
                VALUES
                  (?, ?, ?, 120, 0),
                  (?, ?, ?, 10, 0),
                  (?, ?, ?, 0, 0),
                  (?, ?, ?, 5, 0),
                  (?, ?, ?, 10, 0)
                """, 9_800_000_000_000_070L, WAREHOUSE_ID, SKU_VALID_ID,
                9_800_000_000_000_071L, WAREHOUSE_ID, SKU_DISABLED_ID,
                9_800_000_000_000_072L, WAREHOUSE_ID, SKU_OUT_OF_STOCK_ID,
                9_800_000_000_000_073L, WAREHOUSE_ID, SKU_LIMITED_ID,
                9_800_000_000_000_074L, WAREHOUSE_ID, SKU_OFF_SALE_ID);
    }

    private void insertCartWithAllStates() {
        jdbcTemplate.update("""
                INSERT INTO mall_cart (id, user_id, status)
                VALUES (?, ?, 'ACTIVE')
                """, CART_ID, OWNER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_cart_item
                  (id, cart_id, sku_id, quantity, selected)
                VALUES
                  (?, ?, ?, 2, 1),
                  (?, ?, ?, 1, 1),
                  (?, ?, ?, 1, 1),
                  (?, ?, ?, 6, 1),
                  (?, ?, ?, 1, 1)
                """, 9_800_000_000_000_080L, CART_ID, SKU_VALID_ID,
                9_800_000_000_000_081L, CART_ID, SKU_DISABLED_ID,
                9_800_000_000_000_082L, CART_ID, SKU_OUT_OF_STOCK_ID,
                9_800_000_000_000_083L, CART_ID, SKU_LIMITED_ID,
                9_800_000_000_000_084L, CART_ID, SKU_OFF_SALE_ID);
    }

    private void assertLine(
            JsonNode items,
            long skuId,
            String validity,
            String price,
            long availableQuantity) {
        JsonNode line = findLine(items, skuId);
        assertThat(line.path("validity").asText()).isEqualTo(validity);
        assertThat(line.path("valid").asBoolean()).isEqualTo("VALID".equals(validity));
        assertThat(line.path("currentPrice").asText()).isEqualTo(price);
        assertThat(line.path("availableQuantity").asLong()).isEqualTo(availableQuantity);
    }

    private JsonNode findLine(JsonNode items, long skuId) {
        for (JsonNode item : items) {
            if (Long.toString(skuId).equals(item.path("skuId").asText())) {
                return item;
            }
        }
        throw new AssertionError("Missing cart line for SKU " + skuId);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postItem(
            long userId,
            long skuId,
            int quantity) {
        return post("/api/v1/cart/items")
                .with(customer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(addRequest(skuId, quantity));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder patchItem(
            long userId,
            long skuId,
            String requestBody) {
        return patch("/api/v1/cart/items/{skuId}", skuId)
                .with(customer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder deleteItem(
            long userId,
            long skuId) {
        return delete("/api/v1/cart/items/{skuId}", skuId)
                .with(customer(userId));
    }

    private String addRequest(long skuId, int quantity) {
        return "{\"skuId\":" + skuId + ",\"quantity\":" + quantity + "}";
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor customer(long userId) {
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(userId)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        new SimpleGrantedAuthority("cart:manage-own"));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor operator() {
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(OPERATOR_ID)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_PRODUCT_OPERATOR"),
                        new SimpleGrantedAuthority("catalog:manage"));
    }

    private void addAfterBarrier(CountDownLatch ready, CountDownLatch start) {
        var jwt = Jwt.withTokenValue("synthetic-cart-owner")
                .header("alg", "none")
                .subject(Long.toUnsignedString(OWNER_ID))
                .claim("roles", List.of("CUSTOMER"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        new SimpleGrantedAuthority("cart:manage-own"))));
        try {
            ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent cart test did not start in time.");
            }
            cartService.add(OWNER_ID, SKU_VALID_ID, 1);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrent cart test was interrupted.", exception);
        } finally {
            SecurityContextHolder.clearContext();
        }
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

    private int count(String sql, Object... arguments) {
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, arguments);
        return count == null ? 0 : count;
    }

    private void clearRbacCache() {
        Set<String> keys = redisTemplate.keys("smart-mall:rbac:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    private void deleteTestData() {
        jdbcTemplate.update("DELETE FROM mall_cart_item WHERE cart_id = ?", CART_ID);
        jdbcTemplate.update("DELETE FROM mall_cart WHERE user_id IN (?, ?)", OWNER_ID, OTHER_OWNER_ID);
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE warehouse_id = ?", WAREHOUSE_ID);
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id = ?", WAREHOUSE_ID);
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = ?", MEDIA_ID);
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        jdbcTemplate.update("""
                DELETE FROM mall_sku_spec
                WHERE sku_id IN (?, ?, ?, ?, ?)
                """, SKU_VALID_ID, SKU_DISABLED_ID, SKU_OUT_OF_STOCK_ID,
                SKU_LIMITED_ID, SKU_OFF_SALE_ID);
        jdbcTemplate.update("""
                DELETE FROM mall_sku
                WHERE id IN (?, ?, ?, ?, ?)
                """, SKU_VALID_ID, SKU_DISABLED_ID, SKU_OUT_OF_STOCK_ID,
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
}
