package com.example.smartmall.catalog;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class BrandIT {

    private static final long BRAND_A_ID = 9_600_001L;
    private static final long BRAND_B_ID = 9_600_002L;
    private static final long DELETED_BRAND_ID = 9_600_003L;
    private static final long OPERATOR_ID = 9_600_101L;
    private static final long PRODUCT_ID = 9_600_102L;
    private static final long PRODUCT_B_ID = 9_600_103L;
    private static final long CATEGORY_ID = 2_000_000_000_000_001L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_brand_it")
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
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, sort_order, status, deleted_at)
                VALUES (?, NULL, 'TEST_BRAND_CATEGORY', 'Brand test category',
                        1, '/', 0, 'ENABLED', NULL)
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_brand
                  (id, brand_code, name, description, sort_order, status, version, deleted_at)
                VALUES
                  (?, 'TEST_BRAND_B', 'Beta brand', NULL, 20, 'DISABLED', 2, NULL),
                  (?, 'TEST_BRAND_A', 'Alpha brand', 'Alpha description', 10, 'ENABLED', 1, NULL),
                  (?, 'TEST_BRAND_DELETED', 'Deleted brand', NULL, 1, 'ENABLED', 0,
                   CURRENT_TIMESTAMP(3))
                """, BRAND_B_ID, BRAND_A_ID, DELETED_BRAND_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'brand_operator_test', '$2a$12$test-only-unused-hash',
                        'Brand operator', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-BRAND-PRODUCT', ?, ?, 'Brand count product', 'DRAFT', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, BRAND_A_ID, OPERATOR_ID, OPERATOR_ID);
    }

    @Test
    void adminBrandListRequiresCatalogManage() throws Exception {
        mockMvc.perform(get("/api/v1/admin/brands"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(get("/api/v1/admin/brands")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        mockMvc.perform(post("/api/v1/admin/brands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"TEST_DENIED","name":"Denied"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID)
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Denied","version":1}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        mockMvc.perform(delete("/api/v1/admin/brands/" + BRAND_B_ID)
                        .param("version", "2")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void publicBrandListReturnsOnlyEnabledBrandsWithOnSaleProducts() throws Exception {
        jdbcTemplate.update("UPDATE mall_product SET status = 'ON_SALE' WHERE id = ?", PRODUCT_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-BRAND-PRODUCT-B', ?, ?, 'Second brand product',
                        'ON_SALE', ?, ?)
                """, PRODUCT_B_ID, CATEGORY_ID, BRAND_B_ID, OPERATOR_ID, OPERATOR_ID);

        mockMvc.perform(get("/api/v1/brands"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0]").value("Alpha brand"));

        jdbcTemplate.update("UPDATE mall_brand SET status = 'ENABLED' WHERE id = ?", BRAND_B_ID);
        mockMvc.perform(get("/api/v1/brands"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0]").value("Alpha brand"))
                .andExpect(jsonPath("$.data[1]").value("Beta brand"));
    }

    @Test
    void publicBrandListReturnsEmptyWhenNoProductIsOnSale() throws Exception {
        mockMvc.perform(get("/api/v1/brands"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void adminBrandListReturnsManagementFieldsInStableOrder() throws Exception {
        mockMvc.perform(get("/api/v1/admin/brands")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(Long.toString(BRAND_A_ID)))
                .andExpect(jsonPath("$.data[0].code").value("TEST_BRAND_A"))
                .andExpect(jsonPath("$.data[0].description").value("Alpha description"))
                .andExpect(jsonPath("$.data[0].enabled").value(true))
                .andExpect(jsonPath("$.data[0].productCount").value(1))
                .andExpect(jsonPath("$.data[0].version").value(1))
                .andExpect(jsonPath("$.data[1].code").value("TEST_BRAND_B"))
                .andExpect(jsonPath("$.data[1].enabled").value(false))
                .andExpect(jsonPath("$.data[*].code", not(hasItem("TEST_BRAND_DELETED"))));
    }

    @Test
    void createsDisabledBrandWithNormalizedFields() throws Exception {
        mockMvc.perform(post("/api/v1/admin/brands")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code":" test_brand_created ",
                                  "name":" Created brand ",
                                  "description":" Created description ",
                                  "sort":30
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").isString())
                .andExpect(jsonPath("$.data.code").value("TEST_BRAND_CREATED"))
                .andExpect(jsonPath("$.data.name").value("Created brand"))
                .andExpect(jsonPath("$.data.description").value("Created description"))
                .andExpect(jsonPath("$.data.sort").value(30))
                .andExpect(jsonPath("$.data.enabled").value(false))
                .andExpect(jsonPath("$.data.productCount").value(0))
                .andExpect(jsonPath("$.data.version").value(0));
    }

    @Test
    void deletedBrandCodeRemainsReserved() throws Exception {
        mockMvc.perform(post("/api/v1/admin/brands")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"test_brand_deleted","name":"Replacement"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    @Test
    void updatesMutableFieldsAndClearsDescriptionWithOptimisticLock() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID)
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":" Updated brand ",
                                  "description":null,
                                  "sort":7,
                                  "version":1
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("TEST_BRAND_A"))
                .andExpect(jsonPath("$.data.name").value("Updated brand"))
                .andExpect(jsonPath("$.data.sort").value(7))
                .andExpect(jsonPath("$.data.version").value(2));

        String description = jdbcTemplate.queryForObject(
                "SELECT description FROM mall_brand WHERE id = ?", String.class, BRAND_A_ID);
        assertThat(description).isNull();

        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID)
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Stale update","version":1}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    @Test
    void rejectsInvalidUpdateRequests() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/brands/not-an-id")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Updated","version":1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID)
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID)
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Missing version"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    @Test
    void statusChangeBlocksOnSaleProductsAndUsesOptimisticLock() throws Exception {
        jdbcTemplate.update("UPDATE mall_product SET status = 'ON_SALE' WHERE id = ?", PRODUCT_ID);

        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID + "/status")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled":false,"version":1}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));

        jdbcTemplate.update("UPDATE mall_product SET status = 'OFF_SALE' WHERE id = ?", PRODUCT_ID);
        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID + "/status")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled":false,"version":1}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false))
                .andExpect(jsonPath("$.data.version").value(2));

        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_B_ID + "/status")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled":true,"version":2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andExpect(jsonPath("$.data.version").value(3));
    }

    @Test
    void deleteRequiresDisabledUnreferencedBrandAndCurrentVersion() throws Exception {
        mockMvc.perform(delete("/api/v1/admin/brands/" + BRAND_A_ID)
                        .param("version", "1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage"))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));

        jdbcTemplate.update("UPDATE mall_brand SET status = 'DISABLED' WHERE id = ?", BRAND_A_ID);
        mockMvc.perform(delete("/api/v1/admin/brands/" + BRAND_A_ID)
                        .param("version", "1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage"))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));

        mockMvc.perform(delete("/api/v1/admin/brands/" + BRAND_B_ID)
                        .param("version", "1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        mockMvc.perform(delete("/api/v1/admin/brands/" + BRAND_B_ID)
                        .param("version", "2")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/admin/brands")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].code", not(hasItem("TEST_BRAND_B"))));
    }

    private void deleteTestData() {
        jdbcTemplate.update("DELETE FROM mall_product WHERE id IN (?, ?)", PRODUCT_ID, PRODUCT_B_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM mall_brand WHERE brand_code LIKE 'TEST\\_BRAND\\_%'");
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
