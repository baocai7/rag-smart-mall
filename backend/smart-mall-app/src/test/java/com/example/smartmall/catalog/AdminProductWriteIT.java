package com.example.smartmall.catalog;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.hamcrest.Matchers;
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
class AdminProductWriteIT {

    private static final long CATEGORY_ID = 9_770_001L;
    private static final long OTHER_CATEGORY_ID = 9_770_002L;
    private static final long BRAND_ID = 9_770_003L;
    private static final long OPERATOR_ID = 9_770_004L;
    private static final long EXISTING_PRODUCT_ID = 9_770_010L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_admin_product_write_it")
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
        jdbcTemplate.update("DELETE FROM mall_product WHERE product_no LIKE 'WRITE_%'");
        jdbcTemplate.update("DELETE FROM mall_category WHERE id IN (?, ?)",
                CATEGORY_ID, OTHER_CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM mall_brand WHERE id = ?", BRAND_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, sort_order, status)
                VALUES (?, NULL, 'WRITE_CATEGORY', 'Write category', 1, '/', 1, 'ENABLED'),
                       (?, NULL, 'WRITE_CATEGORY_TWO', 'Write category two', 1, '/', 2, 'DISABLED')
                """, CATEGORY_ID, OTHER_CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_brand
                  (id, brand_code, name, sort_order, status)
                VALUES (?, 'WRITE_BRAND', 'Write brand', 1, 'ENABLED')
                """, BRAND_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'product_write_operator', '$2a$12$test-only-unused-hash',
                        'Product writer', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, status, version,
                   created_by, updated_by)
                VALUES (?, 'WRITE_EXISTING', ?, ?, 'Existing title', 'DRAFT', 2, ?, ?)
                """, EXISTING_PRODUCT_ID, CATEGORY_ID, BRAND_ID, OPERATOR_ID, OPERATOR_ID);
    }

    @Test
    void createRequiresCatalogManageAndCreatesDraftWithNormalizedFields() throws Exception {
        mockMvc.perform(post("/api/v1/admin/products")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/admin/products")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read")))
                        .contentType("application/json")
                        .content("{\"productNo\":\"WRITE_DENIED\",\"categoryId\":9770001,\"title\":\"Denied\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/admin/products")
                        .with(manager())
                        .contentType("application/json")
                        .content("""
                                {
                                  "productNo":" write_new ",
                                  "categoryId":9770001,
                                  "brandId":9770003,
                                  "title":" New product ",
                                  "subtitle":" New subtitle ",
                                  "sellingPoints":[" Quiet "," Long battery "],
                                  "description":" Plain description ",
                                  "servicePolicy":" Seven day return "
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", Matchers.matchesPattern(
                        ".*/api/v1/admin/products/[0-9]+")))
                .andExpect(jsonPath("$.data.productNo").value("WRITE_NEW"))
                .andExpect(jsonPath("$.data.title").value("New product"))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.mysqlVersion").value(0))
                .andExpect(jsonPath("$.data.sellingPoints[0]").value("Quiet"))
                .andExpect(jsonPath("$.data.description").value("Plain description"));
    }

    @Test
    void duplicateNumberAndHtmlDescriptionAreRejected() throws Exception {
        mockMvc.perform(post("/api/v1/admin/products")
                        .with(manager())
                        .contentType("application/json")
                        .content("""
                                {"productNo":"WRITE_EXISTING","categoryId":9770001,
                                 "title":"Duplicate"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        mockMvc.perform(post("/api/v1/admin/products")
                        .with(manager())
                        .contentType("application/json")
                        .content("""
                                {"productNo":"WRITE_HTML","categoryId":9770001,
                                 "title":"Unsafe","description":"<script>alert(1)</script>"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    @Test
    void updateUsesVersionCasAndPreservesDataOnConflict() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/products/" + EXISTING_PRODUCT_ID)
                        .with(manager())
                        .contentType("application/json")
                        .content("""
                                {"title":" Updated title ","description":null,"version":2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Updated title"))
                .andExpect(jsonPath("$.data.description").value(""))
                .andExpect(jsonPath("$.data.mysqlVersion").value(3));

        mockMvc.perform(patch("/api/v1/admin/products/" + EXISTING_PRODUCT_ID)
                        .with(manager())
                        .contentType("application/json")
                        .content("{\"title\":\"Stale\",\"version\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    @Test
    void updateRejectsMissingCategoryAndSoftDeletedProduct() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/products/" + EXISTING_PRODUCT_ID)
                        .with(manager())
                        .contentType("application/json")
                        .content("{\"categoryId\":999999999,\"version\":2}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        jdbcTemplate.update("UPDATE mall_product SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = ?",
                EXISTING_PRODUCT_ID);
        mockMvc.perform(patch("/api/v1/admin/products/" + EXISTING_PRODUCT_ID)
                        .with(manager())
                        .contentType("application/json")
                        .content("{\"title\":\"Deleted\",\"version\":2}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor manager() {
        return jwt()
                .jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
