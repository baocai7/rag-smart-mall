package com.example.smartmall.catalog;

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
class AdminProductDetailIT {

    private static final long CATEGORY_ID = 9_760_001L;
    private static final long BRAND_ID = 9_760_002L;
    private static final long ATTRIBUTE_ID = 9_760_003L;
    private static final long OPERATOR_ID = 9_760_004L;
    private static final long PRODUCT_ID = 9_760_010L;
    private static final long DELETED_PRODUCT_ID = 9_760_011L;
    private static final long ENABLED_SKU_ID = 9_760_020L;
    private static final long DISABLED_SKU_ID = 9_760_021L;
    private static final long FILE_ID = 9_760_030L;
    private static final long MEDIA_ID = 9_760_031L;
    private static final long WAREHOUSE_ID = 9_760_040L;
    private static final long INVENTORY_ID = 9_760_041L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_admin_product_detail_it")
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
        insertFixtures();
    }

    @Test
    void detailRequiresPermissionAndReturnsEditableAggregate() throws Exception {
        mockMvc.perform(get("/api/v1/admin/products/" + PRODUCT_ID))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/products/" + PRODUCT_ID).with(jwt()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        mockMvc.perform(get("/api/v1/admin/products/" + PRODUCT_ID)
                        .with(catalogManager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(Long.toString(PRODUCT_ID)))
                .andExpect(jsonPath("$.data.productNo").value("TEST-ADMIN-DETAIL"))
                .andExpect(jsonPath("$.data.title").value("Draft product"))
                .andExpect(jsonPath("$.data.subtitle").value("Editable subtitle"))
                .andExpect(jsonPath("$.data.brandId").value(Long.toString(BRAND_ID)))
                .andExpect(jsonPath("$.data.brand").value("Draft brand"))
                .andExpect(jsonPath("$.data.categoryId").value(Long.toString(CATEGORY_ID)))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.mysqlVersion").value(7))
                .andExpect(jsonPath("$.data.esVersion").value(3))
                .andExpect(jsonPath("$.data.sellingPoints[0]").value("Quiet"))
                .andExpect(jsonPath("$.data.description").value("Draft description"))
                .andExpect(jsonPath("$.data.usageSummary").value(""))
                .andExpect(jsonPath("$.data.cover").value(
                        "/api/v1/admin/files/" + FILE_ID + "/content"))
                .andExpect(jsonPath("$.data.media[0].fileId").value(Long.toString(FILE_ID)))
                .andExpect(jsonPath("$.data.media[0].main").value(true))
                .andExpect(jsonPath("$.data.skus.length()").value(2))
                .andExpect(jsonPath("$.data.skus[0].id").value(Long.toString(ENABLED_SKU_ID)))
                .andExpect(jsonPath("$.data.skus[0].specs.Color").value("Black"))
                .andExpect(jsonPath("$.data.skus[0].stockHint").value(6))
                .andExpect(jsonPath("$.data.skus[0].onSale").value(true))
                .andExpect(jsonPath("$.data.skus[0].version").value(4))
                .andExpect(jsonPath("$.data.skus[1].onSale").value(false))
                .andExpect(jsonPath("$.data.specAxes[0].name").value("Color"))
                .andExpect(jsonPath("$.data.specAxes[0].values[0]").value("Black"))
                .andExpect(jsonPath("$.data.specAxes[0].values[1]").value("White"))
                .andExpect(content().string(not(containsString("smart-mall-admin-test"))))
                .andExpect(content().string(not(containsString("products/draft.png"))));
    }

    @Test
    void detailValidatesIdAndHidesMissingOrDeletedProducts() throws Exception {
        mockMvc.perform(get("/api/v1/admin/products/not-an-id").with(catalogManager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(get("/api/v1/admin/products/" + DELETED_PRODUCT_ID)
                        .with(catalogManager()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(get("/api/v1/admin/products/9760999").with(catalogManager()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor catalogManager() {
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    private void insertFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_ADMIN_DETAIL_CATEGORY', 'Draft category', 1, '/', 'DISABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_brand (id, brand_code, name, status)
                VALUES (?, 'TEST_ADMIN_DETAIL_BRAND', 'Draft brand', 'DISABLED')
                """, BRAND_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_attribute (id, attribute_code, name, value_type, status)
                VALUES (?, 'TEST_ADMIN_DETAIL_COLOR', 'Color', 'OPTION', 'ENABLED')
                """, ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'admin_product_detail_operator', '$2a$12$test-only-unused-hash',
                        'Admin product detail operator', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, subtitle, selling_points,
                   detail_html, service_policy, status, version, search_version,
                   created_by, updated_by, updated_at)
                VALUES (?, 'TEST-ADMIN-DETAIL', ?, ?, 'Draft product', 'Editable subtitle',
                        JSON_ARRAY('Quiet', 'Portable'), 'Draft description', 'One year',
                        'DRAFT', 7, 3, ?, ?, '2026-09-27 15:00:00')
                """, PRODUCT_ID, CATEGORY_ID, BRAND_ID, OPERATOR_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by, deleted_at)
                VALUES (?, 'TEST-ADMIN-DETAIL-DELETED', ?, 'Deleted product', 'DRAFT', ?, ?,
                        '2026-09-27 15:01:00')
                """, DELETED_PRODUCT_ID, CATEGORY_ID, OPERATOR_ID, OPERATOR_ID);
        insertSku(ENABLED_SKU_ID, "TEST-ADMIN-DETAIL-BLACK", "black", "599.00",
                "699.00", 350, "ENABLED", 0, 4);
        insertSku(DISABLED_SKU_ID, "TEST-ADMIN-DETAIL-WHITE", "white", "579.00",
                null, 360, "DISABLED", 1, 2);
        jdbcTemplate.update("""
                INSERT INTO mall_sku_spec (sku_id, attribute_id, option_code, value_text, sort_order)
                VALUES (?, ?, 'BLACK', 'Black', 0), (?, ?, 'WHITE', 'White', 0)
                """, ENABLED_SKU_ID, ATTRIBUTE_ID, DISABLED_SKU_ID, ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES (?, 'TEST_ADMIN_DETAIL_WH', 'Detail warehouse', 'ENABLED')
                """, WAREHOUSE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version)
                VALUES (?, ?, ?, 8, 2, 1)
                """, INVENTORY_ID, WAREHOUSE_ID, ENABLED_SKU_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-admin-test', 'products/draft.png', 'draft.png',
                        'image/png', 128, UNHEX(SHA2('admin-detail-media', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, FILE_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, 'IMAGE', 1, 0, 'Draft product image')
                """, MEDIA_ID, PRODUCT_ID, FILE_ID);
    }

    private void insertSku(long id, String code, String hashSeed, String price,
            String marketPrice, int weightGrams, String status, int sort, int version) {
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, market_price,
                   weight_grams, status, sort_order, version)
                VALUES (?, ?, ?, JSON_OBJECT(), UNHEX(SHA2(?, 256)), ?, ?, ?, ?, ?, ?)
                """, id, PRODUCT_ID, code, hashSeed, price, marketPrice, weightGrams,
                status, sort, version);
    }

    private void deleteTestData() {
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = ?", MEDIA_ID);
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id = ?", INVENTORY_ID);
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id = ?", WAREHOUSE_ID);
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id IN (?, ?)",
                ENABLED_SKU_ID, DISABLED_SKU_ID);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id IN (?, ?)",
                ENABLED_SKU_ID, DISABLED_SKU_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id IN (?, ?)",
                PRODUCT_ID, DELETED_PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE id = ?", ATTRIBUTE_ID);
        jdbcTemplate.update("DELETE FROM mall_brand WHERE id = ?", BRAND_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
