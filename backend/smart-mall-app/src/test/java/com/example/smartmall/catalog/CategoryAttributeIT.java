package com.example.smartmall.catalog;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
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
class CategoryAttributeIT {

    private static final long CATEGORY_ID = 9_710_001L;
    private static final long ATTRIBUTE_A_ID = 9_710_002L;
    private static final long ATTRIBUTE_B_ID = 9_710_003L;
    private static final long DELETED_CATEGORY_ID = 9_710_004L;
    private static final long ATTRIBUTE_C_ID = 9_710_005L;
    private static final long OPERATOR_ID = 9_710_006L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_category_attribute_it")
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
        jdbcTemplate.update("DELETE FROM mall_category_attribute WHERE category_id = ?", CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE id IN (?, ?, ?)",
                ATTRIBUTE_A_ID, ATTRIBUTE_B_ID, ATTRIBUTE_C_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id IN (?, ?)", CATEGORY_ID, DELETED_CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'category_attribute_write_operator', '$2a$12$test-only-unused-hash',
                        'Category attribute writer', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, sort_order, status, deleted_at)
                VALUES (?, NULL, 'TEST_CATEGORY_ATTRIBUTE', 'Attribute category', 1, '/', 0, 'ENABLED', NULL),
                       (?, NULL, 'TEST_CATEGORY_ATTRIBUTE_DELETED', 'Deleted category', 1, '/', 1, 'DISABLED', CURRENT_TIMESTAMP(3))
                """, CATEGORY_ID, DELETED_CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, unit, option_json, status)
                VALUES (?, 'TEST_CATEGORY_ATTRIBUTE_A', 'Color', 'OPTION', NULL,
                        JSON_ARRAY('Black', 'Silver'), 'ENABLED'),
                       (?, 'TEST_CATEGORY_ATTRIBUTE_B', 'Weight', 'NUMBER', 'kg', NULL, 'DISABLED'),
                       (?, 'TEST_CATEGORY_ATTRIBUTE_C', 'Material', 'TEXT', NULL, NULL, 'ENABLED')
                """, ATTRIBUTE_A_ID, ATTRIBUTE_B_ID, ATTRIBUTE_C_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_category_attribute
                  (category_id, attribute_id, required_flag, sku_flag, sort_order)
                VALUES (?, ?, 1, 1, 20), (?, ?, 0, 0, 10)
                """, CATEGORY_ID, ATTRIBUTE_A_ID, CATEGORY_ID, ATTRIBUTE_B_ID);
    }

    @Test
    void categoryAttributeListRequiresCatalogManage() throws Exception {
        mockMvc.perform(get("/api/v1/admin/categories/" + CATEGORY_ID + "/attributes"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(get("/api/v1/admin/categories/" + CATEGORY_ID + "/attributes")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void categoryAttributeListReturnsTemplateFieldsInStableOrder() throws Exception {
        mockMvc.perform(get("/api/v1/admin/categories/" + CATEGORY_ID + "/attributes")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].attributeId").value(Long.toString(ATTRIBUTE_B_ID)))
                .andExpect(jsonPath("$.data[0].code").value("TEST_CATEGORY_ATTRIBUTE_B"))
                .andExpect(jsonPath("$.data[0].required").value(false))
                .andExpect(jsonPath("$.data[0].sku").value(false))
                .andExpect(jsonPath("$.data[0].sortOrder").value(10))
                .andExpect(jsonPath("$.data[1].attributeId").value(Long.toString(ATTRIBUTE_A_ID)))
                .andExpect(jsonPath("$.data[1].optionJson[0]").value("Black"))
                .andExpect(jsonPath("$.data[1].required").value(true))
                .andExpect(jsonPath("$.data[1].sku").value(true));
    }

    @Test
    void categoryAttributeListRejectsInvalidOrDeletedCategory() throws Exception {
        mockMvc.perform(get("/api/v1/admin/categories/not-an-id/attributes")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(get("/api/v1/admin/categories/" + DELETED_CATEGORY_ID + "/attributes")
                        .with(manager()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    @Test
    void categoryAttributeCreateRequiresCatalogManage() throws Exception {
        String request = """
                {"attributeId":"9710005","required":true,"sku":false,"sortOrder":30}
                """;

        mockMvc.perform(post("/api/v1/admin/categories/" + CATEGORY_ID + "/attributes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(post("/api/v1/admin/categories/" + CATEGORY_ID + "/attributes")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void categoryAttributeCreateReturnsCreatedBinding() throws Exception {
        mockMvc.perform(post("/api/v1/admin/categories/" + CATEGORY_ID + "/attributes")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "attributeId":"9710005",
                                  "required":true,
                                  "sku":false,
                                  "sortOrder":30
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.endsWith("/api/v1/admin/categories/9710001/attributes/9710005")))
                .andExpect(jsonPath("$.data.attributeId").value(Long.toString(ATTRIBUTE_C_ID)))
                .andExpect(jsonPath("$.data.code").value("TEST_CATEGORY_ATTRIBUTE_C"))
                .andExpect(jsonPath("$.data.required").value(true))
                .andExpect(jsonPath("$.data.sku").value(false))
                .andExpect(jsonPath("$.data.sortOrder").value(30));
    }

    @Test
    void categoryAttributeCreateRejectsInvalidMissingOrDuplicateBinding() throws Exception {
        mockMvc.perform(post("/api/v1/admin/categories/" + CATEGORY_ID + "/attributes")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"attributeId":"not-an-id","required":true,"sku":false,"sortOrder":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(post("/api/v1/admin/categories/" + CATEGORY_ID + "/attributes")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"attributeId":"999999999","required":true,"sku":false,"sortOrder":0}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(post("/api/v1/admin/categories/" + CATEGORY_ID + "/attributes")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"attributeId":"9710002","required":false,"sku":false,"sortOrder":0}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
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
