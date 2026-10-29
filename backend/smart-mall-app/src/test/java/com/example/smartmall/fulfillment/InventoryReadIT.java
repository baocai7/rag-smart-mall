package com.example.smartmall.fulfillment;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class InventoryReadIT {

    private static final long FULFILLMENT_USER_ID = 9_828_000_000_000_001L;
    private static final long ADMIN_USER_ID = 9_828_000_000_000_002L;
    private static final long CATEGORY_ID = 9_828_000_000_000_010L;
    private static final long PRODUCT_ID = 9_828_000_000_000_011L;
    private static final long SKU_ONE_ID = 9_828_000_000_000_012L;
    private static final long SKU_TWO_ID = 9_828_000_000_000_013L;
    private static final long WAREHOUSE_ONE_ID = 9_828_000_000_000_020L;
    private static final long WAREHOUSE_TWO_ID = 9_828_000_000_000_021L;
    private static final long INVENTORY_ONE_ID = 9_828_000_000_000_030L;
    private static final long INVENTORY_TWO_ID = 9_828_000_000_000_031L;
    private static final long INVENTORY_THREE_ID = 9_828_000_000_000_032L;
    private static final long LOG_ONE_ID = 9_828_000_000_000_040L;
    private static final long LOG_TWO_ID = 9_828_000_000_000_041L;
    private static final String ENCRYPTION_KEY = base64(
            "0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64(
            "abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withImagePullPolicy(name -> false)
            .withDatabaseName("smart_mall_inventory_read_it")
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
    void requiresAuthenticationAndInventoryPermission() throws Exception {
        mockMvc.perform(get("/api/v1/admin/inventory"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(get("/api/v1/admin/inventory")
                        .with(jwt().jwt(token -> token.subject(
                                Long.toString(FULFILLMENT_USER_ID)))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void fulfillmentOperatorOnlyReadsAssignedWarehouse() throws Exception {
        mockMvc.perform(get("/api/v1/admin/warehouses").with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id")
                        .value(Long.toString(WAREHOUSE_ONE_ID)));

        mockMvc.perform(get("/api/v1/admin/inventory").with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].warehouse.id")
                        .value(Long.toString(WAREHOUSE_ONE_ID)))
                .andExpect(jsonPath("$.data.items[0].onHandQuantity").value(20))
                .andExpect(jsonPath("$.data.items[0].reservedQuantity").value(4))
                .andExpect(jsonPath("$.data.items[0].availableQuantity").value(16))
                .andExpect(jsonPath("$.data.items[0].version").value(7))
                .andExpect(content().string(not(containsString(
                        Long.toString(WAREHOUSE_TWO_ID)))));

        mockMvc.perform(get("/api/v1/admin/inventory")
                        .param("warehouseId", Long.toString(WAREHOUSE_TWO_ID))
                        .with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void platformAdministratorCanReadAndFilterAllWarehouses() throws Exception {
        mockMvc.perform(get("/api/v1/admin/warehouses").with(platformAdministrator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2));

        mockMvc.perform(get("/api/v1/admin/inventory")
                        .param("warehouseId", Long.toString(WAREHOUSE_TWO_ID))
                        .with(platformAdministrator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id")
                        .value(Long.toString(INVENTORY_THREE_ID)))
                .andExpect(jsonPath("$.data.items[0].warehouse.status")
                        .value("DISABLED"));
    }

    @Test
    void readsAccessibleLedgerInFixedNewestFirstOrderAndHidesOtherWarehouse()
            throws Exception {
        mockMvc.perform(get("/api/v1/admin/inventory/{inventoryId}/logs", INVENTORY_ONE_ID)
                        .with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inventoryId")
                        .value(Long.toString(INVENTORY_ONE_ID)))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(LOG_TWO_ID)))
                .andExpect(jsonPath("$.data.items[0].businessType").value("RELEASE"))
                .andExpect(jsonPath("$.data.items[0].deltaReserved").value(-2))
                .andExpect(jsonPath("$.data.items[1].businessType").value("RESERVE"));

        mockMvc.perform(get("/api/v1/admin/inventory/{inventoryId}/logs", INVENTORY_THREE_ID)
                        .with(fulfillmentOperator()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    @Test
    void validatesFiltersAndBindsKeywordWithoutChangingSql() throws Exception {
        mockMvc.perform(get("/api/v1/admin/inventory")
                        .param("page", "0")
                        .with(fulfillmentOperator()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(get("/api/v1/admin/inventory")
                        .param("size", "101")
                        .with(fulfillmentOperator()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(get("/api/v1/admin/inventory")
                        .param("warehouseId", "not-an-id")
                        .with(fulfillmentOperator()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(get("/api/v1/admin/inventory")
                        .param("q", "%' OR 1=1 --")
                        .with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(get("/api/v1/admin/inventory")
                        .param("q", "Demo product")
                        .param("page", "2")
                        .param("size", "1")
                        .with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(1));
    }

    private org.springframework.security.test.web.servlet.request
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor fulfillmentOperator() {
        return jwt()
                .jwt(token -> token.subject(Long.toString(FULFILLMENT_USER_ID)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"),
                        new SimpleGrantedAuthority("inventory:manage"));
    }

    private org.springframework.security.test.web.servlet.request
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor platformAdministrator() {
        return jwt()
                .jwt(token -> token.subject(Long.toString(ADMIN_USER_ID)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"),
                        new SimpleGrantedAuthority("inventory:manage"));
    }

    private void insertFixtures() {
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES
                  (?, 'inventory_fulfillment_test', '$2a$12$test-only-unused-hash',
                   'Inventory fulfillment test', 'ACTIVE'),
                  (?, 'inventory_admin_test', '$2a$12$test-only-unused-hash',
                   'Inventory admin test', 'ACTIVE')
                """, FULFILLMENT_USER_ID, ADMIN_USER_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'FULFILLMENT_OPERATOR'
                """, FULFILLMENT_USER_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN'
                """, ADMIN_USER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, status)
                VALUES (?, NULL, 'TEST_INVENTORY_ROOT', 'Inventory root', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-INVENTORY-PRODUCT', ?, 'Demo product', 'ON_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, ADMIN_USER_ID, ADMIN_USER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status)
                VALUES
                  (?, ?, 'TEST-INVENTORY-SKU-A', JSON_OBJECT(),
                   UNHEX(SHA2('inventory-sku-a', 256)), 99.00, 'ENABLED'),
                  (?, ?, 'TEST-INVENTORY-SKU-B', JSON_OBJECT(),
                   UNHEX(SHA2('inventory-sku-b', 256)), 199.00, 'ENABLED')
                """, SKU_ONE_ID, PRODUCT_ID, SKU_TWO_ID, PRODUCT_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse
                  (id, warehouse_code, name, region_code, status)
                VALUES
                  (?, 'TEST-WH-A', 'Alpha warehouse', 'CN-HB', 'ENABLED'),
                  (?, 'TEST-WH-B', 'Beta warehouse', 'CN-SH', 'DISABLED')
                """, WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user_warehouse (user_id, warehouse_id, assigned_by)
                VALUES (?, ?, ?)
                """, FULFILLMENT_USER_ID, WAREHOUSE_ONE_ID, ADMIN_USER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version, updated_at)
                VALUES
                  (?, ?, ?, 20, 4, 7, '2026-10-02 10:00:00'),
                  (?, ?, ?, 5, 0, 2, '2026-10-02 11:00:00'),
                  (?, ?, ?, 30, 3, 4, '2026-10-02 12:00:00')
                """,
                INVENTORY_ONE_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID,
                INVENTORY_TWO_ID, WAREHOUSE_ONE_ID, SKU_TWO_ID,
                INVENTORY_THREE_ID, WAREHOUSE_TWO_ID, SKU_ONE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id, created_at)
                VALUES
                  (?, ?, ?, 'RESERVE', 'inventory-read-it-reserve',
                   0, 2, 20, 20, 2, 4, 'Test reservation', ?,
                   '01J00000000000000000000001', '2026-10-02 10:10:00'),
                  (?, ?, ?, 'RELEASE', 'inventory-read-it-release',
                   0, -2, 20, 20, 4, 2, 'Test release', ?,
                   '01J00000000000000000000002', '2026-10-02 10:20:00')
                """,
                LOG_ONE_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID, FULFILLMENT_USER_ID,
                LOG_TWO_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID, FULFILLMENT_USER_ID);
    }

    private void deleteFixtures() {
        jdbcTemplate.update("DELETE FROM mall_inventory_log WHERE id IN (?, ?)",
                LOG_ONE_ID, LOG_TWO_ID);
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id IN (?, ?, ?)",
                INVENTORY_ONE_ID, INVENTORY_TWO_ID, INVENTORY_THREE_ID);
        jdbcTemplate.update("DELETE FROM sys_user_warehouse WHERE user_id = ?",
                FULFILLMENT_USER_ID);
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id IN (?, ?)",
                WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id IN (?, ?)",
                SKU_ONE_ID, SKU_TWO_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)",
                FULFILLMENT_USER_ID, ADMIN_USER_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?)",
                FULFILLMENT_USER_ID, ADMIN_USER_ID);
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
