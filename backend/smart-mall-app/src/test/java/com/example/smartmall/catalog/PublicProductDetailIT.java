package com.example.smartmall.catalog;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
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
class PublicProductDetailIT {

    private static final long CATEGORY_ID = 9_730_001L;
    private static final long BRAND_ID = 9_730_002L;
    private static final long OPERATOR_ID = 9_730_003L;
    private static final long PRODUCT_ID = 9_730_004L;
    private static final long OFF_SALE_PRODUCT_ID = 9_730_005L;
    private static final long COLOR_ATTRIBUTE_ID = 9_730_006L;
    private static final long DRIVER_ATTRIBUTE_ID = 9_730_007L;
    private static final long SKU_BLACK_ID = 9_730_008L;
    private static final long SKU_SILVER_ID = 9_730_009L;
    private static final long SKU_DISABLED_ID = 9_730_010L;
    private static final long MAIN_FILE_ID = 9_730_011L;
    private static final long SECOND_FILE_ID = 9_730_012L;
    private static final long FAILED_FILE_ID = 9_730_013L;
    private static final long WAREHOUSE_A_ID = 9_730_014L;
    private static final long WAREHOUSE_B_ID = 9_730_015L;
    private static final long DISABLED_WAREHOUSE_ID = 9_730_016L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_product_detail_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", () -> 1);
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
        deleteTestData();
        insertCatalogFixtures();
        insertSkuFixtures();
        insertMediaFixtures();
        insertInventoryFixtures();
    }

    @Test
    void anonymousDetailReturnsPublishedAggregateInFrontendShape() throws Exception {
        mockMvc.perform(get("/api/v1/products/" + PRODUCT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(Long.toString(PRODUCT_ID)))
                .andExpect(jsonPath("$.data.title").value("Test headphones"))
                .andExpect(jsonPath("$.data.brand").value("Test brand"))
                .andExpect(jsonPath("$.data.price").value("899.00"))
                .andExpect(jsonPath("$.data.onSale").value(true))
                .andExpect(jsonPath("$.data.categoryId").value(Long.toString(CATEGORY_ID)))
                .andExpect(jsonPath("$.data.categoryName").value("Test audio"))
                .andExpect(jsonPath("$.data.subtitle").value("Public detail subtitle"))
                .andExpect(jsonPath("$.data.sellingPoints[0]").value("Noise cancelling"))
                .andExpect(jsonPath("$.data.description").value("<p>Published detail</p>"))
                .andExpect(jsonPath("$.data.usageSummary").value(""))
                .andExpect(jsonPath("$.data.servicePolicy").value("Policy from product data"))
                .andExpect(jsonPath("$.data.cover").value(
                        "/api/v1/files/" + MAIN_FILE_ID + "/content"))
                .andExpect(jsonPath("$.data.images[0]").value(
                        "/api/v1/files/" + MAIN_FILE_ID + "/content"))
                .andExpect(jsonPath("$.data.images[1]").value(
                        "/api/v1/files/" + SECOND_FILE_ID + "/content"))
                .andExpect(jsonPath("$.data.images.length()").value(2))
                .andExpect(jsonPath("$.data.specsTable[0].label").value("Driver"))
                .andExpect(jsonPath("$.data.specsTable[0].value").value("40 mm"))
                .andExpect(jsonPath("$.data.skus.length()").value(2))
                .andExpect(jsonPath("$.data.skus[0].id").value(Long.toString(SKU_BLACK_ID)))
                .andExpect(jsonPath("$.data.skus[0].specs.Color").value("Black"))
                .andExpect(jsonPath("$.data.skus[0].stockHint").value(8))
                .andExpect(jsonPath("$.data.skus[0].onSale").value(true))
                .andExpect(jsonPath("$.data.skus[1].stockHint").value(0))
                .andExpect(jsonPath("$.data.specAxes[0].name").value("Color"))
                .andExpect(jsonPath("$.data.specAxes[0].values[0]").value("Black"))
                .andExpect(jsonPath("$.data.specAxes[0].values[1]").value("Silver"))
                .andExpect(content().string(not(containsString("private/products/"))))
                .andExpect(content().string(not(containsString("smart-mall-test"))));
    }

    @Test
    void detailRejectsInvalidIdAndHidesUnavailableProducts() throws Exception {
        mockMvc.perform(get("/api/v1/products/not-an-id"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(get("/api/v1/products/" + OFF_SALE_PRODUCT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        jdbcTemplate.update("UPDATE mall_product SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = ?",
                PRODUCT_ID);
        mockMvc.perform(get("/api/v1/products/" + PRODUCT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(get("/api/v1/products/18446744073709551615"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    @Test
    void detailOmitsDisabledSkusFailedMediaAndDisabledWarehouseStock() throws Exception {
        mockMvc.perform(get("/api/v1/products/" + PRODUCT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.skus.length()").value(2))
                .andExpect(content().string(not(containsString(Long.toString(SKU_DISABLED_ID)))))
                .andExpect(content().string(not(containsString(Long.toString(FAILED_FILE_ID)))))
                .andExpect(jsonPath("$.data.skus[0].stockHint").value(8));
    }

    private void insertCatalogFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_PRODUCT_DETAIL_CATEGORY', 'Test audio', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_brand
                  (id, brand_code, name, status)
                VALUES (?, 'TEST_PRODUCT_DETAIL_BRAND', 'Test brand', 'ENABLED')
                """, BRAND_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'product_detail_operator', '$2a$12$test-only-unused-hash',
                        'Product detail operator', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, status)
                VALUES (?, 'TEST_COLOR', 'Color', 'TEXT', 'ENABLED')
                """, COLOR_ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, unit, status)
                VALUES (?, 'TEST_DRIVER', 'Driver', 'NUMBER', 'mm', 'ENABLED')
                """, DRIVER_ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, subtitle, selling_points,
                   detail_html, service_policy, status, created_by, updated_by)
                VALUES (?, 'TEST-PUBLIC-DETAIL', ?, ?, 'Test headphones',
                        'Public detail subtitle', JSON_ARRAY('Noise cancelling', 'Long battery'),
                        '<p>Published detail</p>', 'Policy from product data',
                        'ON_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, BRAND_ID, OPERATOR_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-OFF-SALE-DETAIL', ?, ?, 'Off sale detail',
                        'OFF_SALE', ?, ?)
                """, OFF_SALE_PRODUCT_ID, CATEGORY_ID, BRAND_ID, OPERATOR_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product_attribute
                  (id, product_id, attribute_id, value_num, sort_order)
                VALUES (?, ?, ?, 40.000000, 0)
                """, 9_730_101L, PRODUCT_ID, DRIVER_ATTRIBUTE_ID);
    }

    private void insertSkuFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order)
                VALUES
                  (?, ?, 'TEST-DETAIL-BLACK', JSON_OBJECT('Color', 'Black'),
                   UNHEX(SHA2('detail-black', 256)), 899.00, 'ENABLED', 0),
                  (?, ?, 'TEST-DETAIL-SILVER', JSON_OBJECT('Color', 'Silver'),
                   UNHEX(SHA2('detail-silver', 256)), 1099.00, 'ENABLED', 1),
                  (?, ?, 'TEST-DETAIL-DISABLED', JSON_OBJECT('Color', 'Hidden'),
                   UNHEX(SHA2('detail-disabled', 256)), 1.00, 'DISABLED', 2)
                """, SKU_BLACK_ID, PRODUCT_ID, SKU_SILVER_ID, PRODUCT_ID,
                SKU_DISABLED_ID, PRODUCT_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku_spec
                  (sku_id, attribute_id, value_text, sort_order)
                VALUES
                  (?, ?, 'Black', 0),
                  (?, ?, 'Silver', 0),
                  (?, ?, 'Hidden', 0)
                """, SKU_BLACK_ID, COLOR_ATTRIBUTE_ID,
                SKU_SILVER_ID, COLOR_ATTRIBUTE_ID,
                SKU_DISABLED_ID, COLOR_ATTRIBUTE_ID);
    }

    private void insertMediaFixtures() {
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES
                  (?, 'smart-mall-test', 'private/products/main.png', 'main.png',
                   'image/png', 128, UNHEX(SHA2('detail-main', 256)),
                   'PRODUCT_MEDIA', 'ACTIVE', ?),
                  (?, 'smart-mall-test', 'private/products/second.png', 'second.png',
                   'image/png', 128, UNHEX(SHA2('detail-second', 256)),
                   'PRODUCT_MEDIA', 'ACTIVE', ?),
                  (?, 'smart-mall-test', 'private/products/failed.png', 'failed.png',
                   'image/png', 128, UNHEX(SHA2('detail-failed', 256)),
                   'PRODUCT_MEDIA', 'FAILED', ?)
                """, MAIN_FILE_ID, OPERATOR_ID, SECOND_FILE_ID, OPERATOR_ID,
                FAILED_FILE_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES
                  (?, ?, ?, 'IMAGE', 1, 10, 'Main'),
                  (?, ?, ?, 'IMAGE', 0, 0, 'Second'),
                  (?, ?, ?, 'IMAGE', 0, 20, 'Failed')
                """, 9_730_201L, PRODUCT_ID, MAIN_FILE_ID,
                9_730_202L, PRODUCT_ID, SECOND_FILE_ID,
                9_730_203L, PRODUCT_ID, FAILED_FILE_ID);
    }

    private void insertInventoryFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES
                  (?, 'TEST_DETAIL_WH_A', 'Warehouse A', 'ENABLED'),
                  (?, 'TEST_DETAIL_WH_B', 'Warehouse B', 'ENABLED'),
                  (?, 'TEST_DETAIL_WH_DISABLED', 'Disabled warehouse', 'DISABLED')
                """, WAREHOUSE_A_ID, WAREHOUSE_B_ID, DISABLED_WAREHOUSE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty)
                VALUES
                  (?, ?, ?, 7, 2),
                  (?, ?, ?, 4, 1),
                  (?, ?, ?, 100, 0)
                """, 9_730_301L, WAREHOUSE_A_ID, SKU_BLACK_ID,
                9_730_302L, WAREHOUSE_B_ID, SKU_BLACK_ID,
                9_730_303L, DISABLED_WAREHOUSE_ID, SKU_BLACK_ID);
    }

    private void deleteTestData() {
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id BETWEEN ? AND ?",
                9_730_301L, 9_730_303L);
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id IN (?, ?, ?)",
                WAREHOUSE_A_ID, WAREHOUSE_B_ID, DISABLED_WAREHOUSE_ID);
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id BETWEEN ? AND ?",
                9_730_201L, 9_730_203L);
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id IN (?, ?, ?)",
                MAIN_FILE_ID, SECOND_FILE_ID, FAILED_FILE_ID);
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id IN (?, ?, ?)",
                SKU_BLACK_ID, SKU_SILVER_ID, SKU_DISABLED_ID);
        jdbcTemplate.update("DELETE FROM mall_product_attribute WHERE id = ?", 9_730_101L);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id IN (?, ?, ?)",
                SKU_BLACK_ID, SKU_SILVER_ID, SKU_DISABLED_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id IN (?, ?)",
                PRODUCT_ID, OFF_SALE_PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE id IN (?, ?)",
                COLOR_ATTRIBUTE_ID, DRIVER_ATTRIBUTE_ID);
        jdbcTemplate.update("DELETE FROM mall_brand WHERE id = ?", BRAND_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
