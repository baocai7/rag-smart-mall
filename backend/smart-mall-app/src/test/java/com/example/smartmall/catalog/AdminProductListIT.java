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
class AdminProductListIT {

    private static final long ROOT_CATEGORY_ID = 9_750_001L;
    private static final long CHILD_CATEGORY_ID = 9_750_002L;
    private static final long OTHER_CATEGORY_ID = 9_750_003L;
    private static final long BRAND_A_ID = 9_750_004L;
    private static final long BRAND_B_ID = 9_750_005L;
    private static final long OPERATOR_ID = 9_750_006L;
    private static final long DRAFT_PRODUCT_ID = 9_750_010L;
    private static final long PENDING_PRODUCT_ID = 9_750_011L;
    private static final long ON_SALE_PRODUCT_ID = 9_750_012L;
    private static final long OFF_SALE_PRODUCT_ID = 9_750_013L;
    private static final long DELETED_PRODUCT_ID = 9_750_014L;
    private static final long COVER_FILE_ID = 9_750_030L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_admin_product_list_it")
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
    void listRequiresCatalogPermissionAndReturnsAllManagedStatuses() throws Exception {
        mockMvc.perform(get("/api/v1/admin/products"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/products").with(jwt()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        mockMvc.perform(get("/api/v1/admin/products")
                        .with(catalogManager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.items.length()").value(4))
                .andExpect(jsonPath("$.data.items[0].id")
                        .value(Long.toString(OFF_SALE_PRODUCT_ID)))
                .andExpect(jsonPath("$.data.items[0].status").value("OFF_SALE"))
                .andExpect(jsonPath("$.data.items[1].id")
                        .value(Long.toString(ON_SALE_PRODUCT_ID)))
                .andExpect(jsonPath("$.data.items[1].skuCount").value(2))
                .andExpect(jsonPath("$.data.items[1].price").value("199.00"))
                .andExpect(jsonPath("$.data.items[1].mysqlVersion").value(7))
                .andExpect(jsonPath("$.data.items[1].esVersion").value(5))
                .andExpect(jsonPath("$.data.items[2].cover").value(
                        "/api/v1/admin/files/" + COVER_FILE_ID + "/content"))
                .andExpect(content().string(not(containsString(
                        Long.toString(DELETED_PRODUCT_ID)))))
                .andExpect(content().string(not(containsString("private/admin-products/"))))
                .andExpect(content().string(not(containsString("smart-mall-admin-product-test"))));
    }

    @Test
    void listFiltersKeywordCategoryStatusAndPaginates() throws Exception {
        var authorized = catalogManager();

        mockMvc.perform(get("/api/v1/admin/products")
                        .param("q", "Alpha")
                        .with(authorized))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(get("/api/v1/admin/products")
                        .param("q", Long.toString(ON_SALE_PRODUCT_ID))
                        .with(authorized))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id")
                        .value(Long.toString(ON_SALE_PRODUCT_ID)));

        mockMvc.perform(get("/api/v1/admin/products")
                        .param("categoryId", Long.toString(ROOT_CATEGORY_ID))
                        .param("status", "ON_SALE")
                        .with(authorized))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id")
                        .value(Long.toString(ON_SALE_PRODUCT_ID)));

        mockMvc.perform(get("/api/v1/admin/products")
                        .param("page", "2")
                        .param("size", "1")
                        .with(authorized))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.size").value(1))
                .andExpect(jsonPath("$.data.items[0].id")
                        .value(Long.toString(ON_SALE_PRODUCT_ID)));
    }

    @Test
    void listRejectsInvalidFilters() throws Exception {
        assertBadRequest("categoryId", "not-an-id");
        assertBadRequest("status", "ARCHIVED");
        assertBadRequest("page", "0");
        assertBadRequest("size", "101");
        assertBadRequest("q", "x".repeat(201));
    }

    private void assertBadRequest(String name, String value) throws Exception {
        mockMvc.perform(get("/api/v1/admin/products")
                        .param(name, value)
                        .with(catalogManager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    private void insertFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, status)
                VALUES
                  (?, NULL, 'TEST_ADMIN_PRODUCT_ROOT', 'Root category', 1, '/', 'ENABLED'),
                  (?, ?, 'TEST_ADMIN_PRODUCT_CHILD', 'Child category', 2, ?, 'ENABLED'),
                  (?, NULL, 'TEST_ADMIN_PRODUCT_OTHER', 'Other category', 1, '/', 'DISABLED')
                """, ROOT_CATEGORY_ID, CHILD_CATEGORY_ID, ROOT_CATEGORY_ID,
                "/" + ROOT_CATEGORY_ID + "/", OTHER_CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_brand (id, brand_code, name, status)
                VALUES
                  (?, 'TEST_ADMIN_PRODUCT_BRAND_A', 'Alpha brand', 'ENABLED'),
                  (?, 'TEST_ADMIN_PRODUCT_BRAND_B', 'Beta brand', 'DISABLED')
                """, BRAND_A_ID, BRAND_B_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'admin_product_list_operator', '$2a$12$test-only-unused-hash',
                        'Admin product list operator', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);

        insertProduct(DRAFT_PRODUCT_ID, "TEST-ADMIN-DRAFT", ROOT_CATEGORY_ID, BRAND_A_ID,
                "Alpha draft", "DRAFT", 1, 0, "2026-09-27 10:00:00", false);
        insertProduct(PENDING_PRODUCT_ID, "TEST-ADMIN-PENDING", CHILD_CATEGORY_ID, BRAND_A_ID,
                "Alpha pending", "PENDING_REVIEW", 3, 0, "2026-09-27 11:00:00", false);
        insertProduct(ON_SALE_PRODUCT_ID, "TEST-ADMIN-ON-SALE", CHILD_CATEGORY_ID, BRAND_B_ID,
                "Public product", "ON_SALE", 7, 5, "2026-09-27 12:00:00", false);
        insertProduct(OFF_SALE_PRODUCT_ID, "TEST-ADMIN-OFF-SALE", OTHER_CATEGORY_ID, null,
                "Retired product", "OFF_SALE", 9, 8, "2026-09-27 13:00:00", false);
        insertProduct(DELETED_PRODUCT_ID, "TEST-ADMIN-DELETED", OTHER_CATEGORY_ID, null,
                "Deleted product", "DRAFT", 1, 0, "2026-09-27 14:00:00", true);

        insertSku(9_750_020L, PENDING_PRODUCT_ID, "TEST-ADMIN-PENDING-SKU", "pending", "299.00");
        insertSku(9_750_021L, ON_SALE_PRODUCT_ID, "TEST-ADMIN-ON-SALE-A", "on-sale-a", "399.00");
        insertSku(9_750_022L, ON_SALE_PRODUCT_ID, "TEST-ADMIN-ON-SALE-B", "on-sale-b", "199.00");
        insertSku(9_750_023L, DELETED_PRODUCT_ID, "TEST-ADMIN-DELETED-SKU", "deleted", "1.00");

        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES
                  (?, 'smart-mall-admin-product-test', 'private/admin-products/cover.png',
                   'cover.png', 'image/png', 128, UNHEX(SHA2('admin-product-cover', 256)),
                   'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, COVER_FILE_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order)
                VALUES (97500301, ?, ?, 'IMAGE', 1, 0)
                """, PENDING_PRODUCT_ID, COVER_FILE_ID);
    }

    private void insertProduct(long id, String number, long categoryId, Long brandId,
            String title, String status, int version, long searchVersion,
            String updatedAt, boolean deleted) {
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, status, version,
                   search_version, created_by, updated_by, updated_at, deleted_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, number, categoryId, brandId, title, status, version, searchVersion,
                OPERATOR_ID, OPERATOR_ID, java.sql.Timestamp.valueOf(updatedAt),
                deleted ? java.sql.Timestamp.valueOf("2026-09-27 14:30:00") : null);
    }

    private void insertSku(long id, long productId, String code, String hashSeed, String price) {
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status)
                VALUES (?, ?, ?, JSON_OBJECT(), UNHEX(SHA2(?, 256)), ?, 'ENABLED')
                """, id, productId, code, hashSeed, price);
    }

    private void deleteTestData() {
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = 97500301");
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", COVER_FILE_ID);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id BETWEEN 9750020 AND 9750023");
        jdbcTemplate.update("DELETE FROM mall_product WHERE id BETWEEN 9750010 AND 9750014");
        jdbcTemplate.update("DELETE FROM mall_brand WHERE id IN (?, ?)", BRAND_A_ID, BRAND_B_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CHILD_CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id IN (?, ?)",
                ROOT_CATEGORY_ID, OTHER_CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
    }

    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor catalogManager() {
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
