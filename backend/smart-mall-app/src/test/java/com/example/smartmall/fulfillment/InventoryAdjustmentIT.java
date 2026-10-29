package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
class InventoryAdjustmentIT {

    private static final long OPERATOR_ID = 9_829_000_000_000_001L;
    private static final long ADMIN_ID = 9_829_000_000_000_002L;
    private static final long CATEGORY_ID = 9_829_000_000_000_010L;
    private static final long PRODUCT_ID = 9_829_000_000_000_011L;
    private static final long SKU_ID = 9_829_000_000_000_012L;
    private static final long WAREHOUSE_ONE_ID = 9_829_000_000_000_020L;
    private static final long WAREHOUSE_TWO_ID = 9_829_000_000_000_021L;
    private static final long INVENTORY_ONE_ID = 9_829_000_000_000_030L;
    private static final long INVENTORY_TWO_ID = 9_829_000_000_000_031L;
    private static final String ENCRYPTION_KEY = base64(
            "0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64(
            "abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withImagePullPolicy(name -> false)
            .withDatabaseName("smart_mall_inventory_adjustment_it")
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
        registry.add("management.health.redis.enabled", () -> "false");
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
        deleteFixtures();
        insertFixtures();
    }

    @Test
    void requiresAuthenticationPermissionAndWarehouseScope() throws Exception {
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-auth", 3, 4, "Cycle count"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-no-permission", 3, 4, "Cycle count")
                        .with(jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))))
                .andExpect(status().isForbidden());

        mockMvc.perform(adjust(INVENTORY_TWO_ID, "adjust-other-warehouse", 3, 2, "Cycle count")
                        .with(fulfillmentOperator()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    @Test
    void replayStillRequiresCurrentWarehouseAccess() throws Exception {
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-revoked", 1, 4, "Cycle count")
                        .with(fulfillmentOperator()))
                .andExpect(status().isOk());

        jdbcTemplate.update("DELETE FROM sys_user_warehouse WHERE user_id = ?", OPERATOR_ID);

        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-revoked", 1, 4, "Cycle count")
                        .with(fulfillmentOperator()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        assertThat(quantity("on_hand_qty", INVENTORY_ONE_ID)).isEqualTo(21);
        assertThat(adjustmentLogCount("adjust-revoked")).isEqualTo(1);
    }

    @Test
    void adjustsOnHandWithOptimisticVersionAndWritesLedger() throws Exception {
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-success", -3, 4, "Damaged units")
                        .with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.data.inventoryId")
                        .value(Long.toString(INVENTORY_ONE_ID)))
                .andExpect(jsonPath("$.data.deltaOnHand").value(-3))
                .andExpect(jsonPath("$.data.beforeOnHand").value(20))
                .andExpect(jsonPath("$.data.afterOnHand").value(17))
                .andExpect(jsonPath("$.data.reservedQuantity").value(5))
                .andExpect(jsonPath("$.data.version").value(5))
                .andExpect(jsonPath("$.data.actorUserId").value(Long.toString(OPERATOR_ID)));

        assertThat(quantity("on_hand_qty", INVENTORY_ONE_ID)).isEqualTo(17);
        assertThat(quantity("reserved_qty", INVENTORY_ONE_ID)).isEqualTo(5);
        assertThat(quantity("version", INVENTORY_ONE_ID)).isEqualTo(5);
        assertThat(adjustmentLogCount("adjust-success")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT request_hash IS NOT NULL AND before_version = 4 AND after_version = 5
                FROM mall_inventory_log WHERE idempotency_key = ?
                """, Boolean.class, "adjust-success")).isTrue();
    }

    @Test
    void replaysSameRequestAndRejectsKeyReuseWithDifferentPayload() throws Exception {
        var first = adjust(INVENTORY_ONE_ID, "adjust-replay", 2, 4, "Count correction")
                .with(fulfillmentOperator());
        mockMvc.perform(first)
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "false"));

        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-replay", 2, 4, "Count correction")
                        .with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.data.afterOnHand").value(22))
                .andExpect(jsonPath("$.data.version").value(5));

        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-replay", 3, 4, "Count correction")
                        .with(fulfillmentOperator()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(quantity("on_hand_qty", INVENTORY_ONE_ID)).isEqualTo(22);
        assertThat(adjustmentLogCount("adjust-replay")).isEqualTo(1);
    }

    @Test
    void rejectsStaleVersionAndQuantityBelowReservedWithoutPartialWrite() throws Exception {
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-stale", 1, 3, "Stale request")
                        .with(fulfillmentOperator()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-negative", -16, 4, "Invalid shrink")
                        .with(fulfillmentOperator()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));

        assertThat(quantity("on_hand_qty", INVENTORY_ONE_ID)).isEqualTo(20);
        assertThat(quantity("version", INVENTORY_ONE_ID)).isEqualTo(4);
        assertThat(adjustmentLogCount("adjust-stale")).isZero();
        assertThat(adjustmentLogCount("adjust-negative")).isZero();
    }

    @Test
    void validatesRequiredFieldsAndAllowsAdministratorGlobalScope() throws Exception {
        mockMvc.perform(post("/api/v1/admin/inventory/{inventoryId}/adjustments", INVENTORY_ONE_ID)
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deltaOnHand\":1,\"version\":4,\"reason\":\"Count\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-no-reason", 1, 4, "   ")
                        .with(fulfillmentOperator()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(adjust(INVENTORY_TWO_ID, "adjust-admin", 5, 2, "Admin count")
                        .with(platformAdministrator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.afterOnHand").value(15))
                .andExpect(jsonPath("$.data.version").value(3));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder adjust(
            long inventoryId,
            String key,
            int delta,
            int version,
            String reason) {
        return post("/api/v1/admin/inventory/{inventoryId}/adjustments", inventoryId)
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"deltaOnHand":%d,"version":%d,"reason":"%s"}
                        """.formatted(delta, version, reason));
    }

    private org.springframework.security.test.web.servlet.request
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor fulfillmentOperator() {
        return jwt()
                .jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"),
                        new SimpleGrantedAuthority("inventory:manage"));
    }

    private org.springframework.security.test.web.servlet.request
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor platformAdministrator() {
        return jwt()
                .jwt(token -> token.subject(Long.toString(ADMIN_ID)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"),
                        new SimpleGrantedAuthority("inventory:manage"));
    }

    private int quantity(String column, long inventoryId) {
        return jdbcTemplate.queryForObject(
                "SELECT " + column + " FROM mall_inventory WHERE id = ?",
                Integer.class,
                inventoryId);
    }

    private int adjustmentLogCount(String key) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE idempotency_key = ? AND biz_type = 'ADJUST'
                """, Integer.class, key);
    }

    private void insertFixtures() {
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES
                  (?, 'adjustment_operator', '$2a$12$test-only-unused-hash',
                   'Adjustment operator', 'ACTIVE'),
                  (?, 'adjustment_admin', '$2a$12$test-only-unused-hash',
                   'Adjustment admin', 'ACTIVE')
                """, OPERATOR_ID, ADMIN_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'FULFILLMENT_OPERATOR'
                """, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN'
                """, ADMIN_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, status)
                VALUES (?, NULL, 'TEST_ADJUSTMENT_ROOT', 'Adjustment root', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-ADJUSTMENT-PRODUCT', ?, 'Adjustment product',
                        'ON_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, ADMIN_ID, ADMIN_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status)
                VALUES (?, ?, 'TEST-ADJUSTMENT-SKU', JSON_OBJECT(),
                        UNHEX(SHA2('adjustment-sku', 256)), 99.00, 'ENABLED')
                """, SKU_ID, PRODUCT_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES
                  (?, 'TEST-ADJUST-WH-A', 'Adjustment warehouse A', 'ENABLED'),
                  (?, 'TEST-ADJUST-WH-B', 'Adjustment warehouse B', 'ENABLED')
                """, WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user_warehouse (user_id, warehouse_id, assigned_by)
                VALUES (?, ?, ?)
                """, OPERATOR_ID, WAREHOUSE_ONE_ID, ADMIN_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version)
                VALUES
                  (?, ?, ?, 20, 5, 4),
                  (?, ?, ?, 10, 2, 2)
                """,
                INVENTORY_ONE_ID, WAREHOUSE_ONE_ID, SKU_ID,
                INVENTORY_TWO_ID, WAREHOUSE_TWO_ID, SKU_ID);
    }

    private void deleteFixtures() {
        jdbcTemplate.update("""
                DELETE FROM mall_inventory_log
                WHERE warehouse_id IN (?, ?) AND sku_id = ?
                """, WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID, SKU_ID);
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id IN (?, ?)",
                INVENTORY_ONE_ID, INVENTORY_TWO_ID);
        jdbcTemplate.update("DELETE FROM sys_user_warehouse WHERE user_id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id IN (?, ?)",
                WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id = ?", SKU_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)",
                OPERATOR_ID, ADMIN_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?)", OPERATOR_ID, ADMIN_ID);
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
