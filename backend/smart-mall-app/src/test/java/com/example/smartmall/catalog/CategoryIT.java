package com.example.smartmall.catalog;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
class CategoryIT {

    private static final long ROOT_B_ID = 9_500_001L;
    private static final long ROOT_A_ID = 9_500_002L;
    private static final long CHILD_Z_ID = 9_500_003L;
    private static final long CHILD_A_ID = 9_500_004L;
    private static final long DISABLED_CHILD_ID = 9_500_005L;
    private static final long DELETED_CHILD_ID = 9_500_006L;
    private static final long DISABLED_ROOT_ID = 9_500_007L;
    private static final long HIDDEN_DESCENDANT_ID = 9_500_008L;
    private static final long OPERATOR_ID = 9_500_101L;
    private static final long PRODUCT_ID = 9_500_102L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_category_it")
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
        deleteTestProductData();
        deleteTestCategories();
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, sort_order, status, deleted_at)
                VALUES
                  (?, NULL, 'TEST_ROOT_B', 'Beta root', 1, '/', 5, 'ENABLED', NULL),
                  (?, NULL, 'TEST_ROOT_A', 'Alpha root', 1, '/', 20, 'ENABLED', NULL),
                  (?, ?, 'TEST_CHILD_Z', 'Zulu child', 2, '/TEST_ROOT_A/', 10, 'ENABLED', NULL),
                  (?, ?, 'TEST_CHILD_A', 'Alpha child', 2, '/TEST_ROOT_A/', 10, 'ENABLED', NULL),
                  (?, ?, 'TEST_DISABLED_CHILD', 'Disabled child', 2, '/TEST_ROOT_A/', 1, 'DISABLED', NULL),
                  (?, ?, 'TEST_DELETED_CHILD', 'Deleted child', 2, '/TEST_ROOT_A/', 1, 'ENABLED', CURRENT_TIMESTAMP(3)),
                  (?, NULL, 'TEST_DISABLED_ROOT', 'Disabled root', 1, '/', 1, 'DISABLED', NULL),
                  (?, ?, 'TEST_HIDDEN_DESCENDANT', 'Hidden descendant', 2, '/TEST_DISABLED_ROOT/', 1, 'ENABLED', NULL)
                """,
                ROOT_B_ID,
                ROOT_A_ID,
                CHILD_Z_ID, ROOT_A_ID,
                CHILD_A_ID, ROOT_A_ID,
                DISABLED_CHILD_ID, ROOT_A_ID,
                DELETED_CHILD_ID, ROOT_A_ID,
                DISABLED_ROOT_ID,
                HIDDEN_DESCENDANT_ID, DISABLED_ROOT_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'category_operator_test', '$2a$12$test-only-unused-hash',
                        'Category operator', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-CATEGORY-PRODUCT', ?, 'Category count product', 'DRAFT', ?, ?)
                """, PRODUCT_ID, CHILD_A_ID, OPERATOR_ID, OPERATOR_ID);
    }

    @Test
    void publicTreeReturnsOnlyVisibleAncestryInStableOrder() throws Exception {
        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(Long.toString(ROOT_B_ID)))
                .andExpect(jsonPath("$.data[0].code").value("TEST_ROOT_B"))
                .andExpect(jsonPath("$.data[0].level").value(1))
                .andExpect(jsonPath("$.data[0].children.length()").value(0))
                .andExpect(jsonPath("$.data[1].code").value("TEST_ROOT_A"))
                .andExpect(jsonPath("$.data[1].children.length()").value(2))
                .andExpect(jsonPath("$.data[1].children[0].code").value("TEST_CHILD_A"))
                .andExpect(jsonPath("$.data[1].children[1].code").value("TEST_CHILD_Z"));
    }

    @Test
    void emptyCatalogReturnsEmptyArray() throws Exception {
        deleteTestProductData();
        deleteTestCategories();

        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void adminListRequiresCatalogManageAndReturnsManagementFields() throws Exception {
        mockMvc.perform(get("/api/v1/admin/categories"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(get("/api/v1/admin/categories")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        mockMvc.perform(get("/api/v1/admin/categories")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(7))
                .andExpect(jsonPath("$.data[*].code", hasItem("TEST_DISABLED_ROOT")))
                .andExpect(jsonPath(
                        "$.data[?(@.code == 'TEST_DISABLED_ROOT')].enabled", hasItem(false)))
                .andExpect(jsonPath(
                        "$.data[?(@.code == 'TEST_CHILD_A')].productCount", hasItem(1)))
                .andExpect(jsonPath(
                        "$.data[?(@.code == 'TEST_CHILD_A')].version", hasItem(0)))
                .andExpect(jsonPath("$.data[*].code", not(hasItem("TEST_DELETED_CHILD"))));
    }

    private void deleteTestProductData() {
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
    }

    private void deleteTestCategories() {
        jdbcTemplate.update("""
                DELETE FROM mall_category
                WHERE id IN (?, ?, ?, ?, ?, ?)
                """, CHILD_Z_ID, CHILD_A_ID, DISABLED_CHILD_ID, DELETED_CHILD_ID,
                HIDDEN_DESCENDANT_ID, 9_500_009L);
        jdbcTemplate.update("""
                DELETE FROM mall_category
                WHERE id IN (?, ?, ?)
                """, ROOT_B_ID, ROOT_A_ID, DISABLED_ROOT_ID);
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
