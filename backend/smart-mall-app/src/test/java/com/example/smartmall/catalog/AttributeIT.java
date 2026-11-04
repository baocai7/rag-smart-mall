package com.example.smartmall.catalog;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
class AttributeIT {

    private static final long ATTRIBUTE_A_ID = 9_700_001L;
    private static final long ATTRIBUTE_B_ID = 9_700_002L;
    private static final long OPERATOR_ID = 9_700_003L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_attribute_it")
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
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE attribute_code LIKE 'TEST\\_ATTRIBUTE\\_%'");
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'attribute_write_operator', '$2a$12$test-only-unused-hash',
                        'Attribute writer', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, unit, option_json, status)
                VALUES
                  (?, 'TEST_ATTRIBUTE_B', 'Weight', 'NUMBER', 'kg', NULL, 'DISABLED'),
                  (?, 'TEST_ATTRIBUTE_A', 'Color', 'OPTION', NULL,
                   JSON_ARRAY('Black', 'Silver'), 'ENABLED')
                """, ATTRIBUTE_B_ID, ATTRIBUTE_A_ID);
    }

    @Test
    void adminAttributeListRequiresCatalogManage() throws Exception {
        mockMvc.perform(get("/api/v1/admin/attributes"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(get("/api/v1/admin/attributes")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void adminAttributeListReturnsJsonOptionsAndStableCodeOrder() throws Exception {
        mockMvc.perform(get("/api/v1/admin/attributes")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(Long.toString(ATTRIBUTE_A_ID)))
                .andExpect(jsonPath("$.data[0].code").value("TEST_ATTRIBUTE_A"))
                .andExpect(jsonPath("$.data[0].name").value("Color"))
                .andExpect(jsonPath("$.data[0].valueType").value("OPTION"))
                .andExpect(jsonPath("$.data[0].unit").doesNotExist())
                .andExpect(jsonPath("$.data[0].optionJson[0]").value("Black"))
                .andExpect(jsonPath("$.data[0].optionJson[1]").value("Silver"))
                .andExpect(jsonPath("$.data[0].enabled").value(true))
                .andExpect(jsonPath("$.data[1].code").value("TEST_ATTRIBUTE_B"))
                .andExpect(jsonPath("$.data[1].unit").value("kg"))
                .andExpect(jsonPath("$.data[1].optionJson").doesNotExist())
                .andExpect(jsonPath("$.data[1].enabled").value(false));
    }

    @Test
    void adminAttributeCreateRequiresCatalogManage() throws Exception {
        String request = """
                {"code":"TEST_ATTRIBUTE_NEW","name":"Material","valueType":"TEXT"}
                """;

        mockMvc.perform(post("/api/v1/admin/attributes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(post("/api/v1/admin/attributes")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void adminAttributeCreateNormalizesAndReturnsOptionAttribute() throws Exception {
        mockMvc.perform(post("/api/v1/admin/attributes")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code":" test_attribute_new ",
                                  "name":" Finish ",
                                  "valueType":" option ",
                                  "unit":" ",
                                  "options":[" Matte ","Glossy"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.matchesPattern(".*/api/v1/admin/attributes/[0-9]+")))
                .andExpect(jsonPath("$.data.id").isString())
                .andExpect(jsonPath("$.data.code").value("TEST_ATTRIBUTE_NEW"))
                .andExpect(jsonPath("$.data.name").value("Finish"))
                .andExpect(jsonPath("$.data.valueType").value("OPTION"))
                .andExpect(jsonPath("$.data.unit").doesNotExist())
                .andExpect(jsonPath("$.data.optionJson[0]").value("Matte"))
                .andExpect(jsonPath("$.data.optionJson[1]").value("Glossy"))
                .andExpect(jsonPath("$.data.enabled").value(true));
    }

    @Test
    void adminAttributeCreateRejectsInvalidOptionCombinations() throws Exception {
        mockMvc.perform(post("/api/v1/admin/attributes")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"TEST_ATTRIBUTE_NEW","name":"Finish","valueType":"OPTION"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(post("/api/v1/admin/attributes")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code":"TEST_ATTRIBUTE_NEW",
                                  "name":"Finish",
                                  "valueType":"TEXT",
                                  "options":["Unexpected"]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(post("/api/v1/admin/attributes")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code":"TEST_ATTRIBUTE_NEW",
                                  "name":"Finish",
                                  "valueType":"OPTION",
                                  "options":["Matte"," Matte "]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    @Test
    void adminAttributeCreateRejectsDuplicateCode() throws Exception {
        mockMvc.perform(post("/api/v1/admin/attributes")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"test_attribute_a","name":"Other","valueType":"TEXT"}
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
