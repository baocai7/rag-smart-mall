package com.example.smartmall.catalog;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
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
class AdminProductSkuWriteIT {

    private static final long CATEGORY_ID = 9_780_001L;
    private static final long COLOR_ATTRIBUTE_ID = 9_780_002L;
    private static final long SIZE_ATTRIBUTE_ID = 9_780_003L;
    private static final long OPERATOR_ID = 9_780_004L;
    private static final long PRODUCT_ID = 9_780_010L;
    private static final long EXISTING_SKU_ID = 9_780_020L;
    private static final long ORDER_ID = 9_780_030L;
    private static final long ORDER_ITEM_ID = 9_780_031L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_admin_product_sku_write_it")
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
    void resetState() throws Exception {
        jdbcTemplate.update("DELETE FROM mall_order_item WHERE id = ?", ORDER_ITEM_ID);
        jdbcTemplate.update("DELETE FROM mall_order WHERE id = ?", ORDER_ID);
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id = ?", EXISTING_SKU_ID);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE product_id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_category_attribute WHERE category_id = ?", CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE id IN (?, ?)",
                COLOR_ATTRIBUTE_ID, SIZE_ATTRIBUTE_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);

        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'SKU_WRITE_CATEGORY', 'SKU write category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, option_json, status)
                VALUES (?, 'SKU_WRITE_COLOR', 'Color', 'OPTION',
                        JSON_ARRAY('Black', 'Silver'), 'ENABLED'),
                       (?, 'SKU_WRITE_SIZE', 'Size', 'TEXT', NULL, 'ENABLED')
                """, COLOR_ATTRIBUTE_ID, SIZE_ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_category_attribute
                  (category_id, attribute_id, required_flag, sku_flag, sort_order)
                VALUES (?, ?, 1, 1, 0), (?, ?, 1, 1, 1)
                """, CATEGORY_ID, COLOR_ATTRIBUTE_ID, CATEGORY_ID, SIZE_ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'sku_write_operator', '$2a$12$test-only-unused-hash',
                        'SKU writer', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, version,
                   created_by, updated_by)
                VALUES (?, 'SKU_WRITE_PRODUCT', ?, 'SKU write product', 'DRAFT', 3, ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OPERATOR_ID, OPERATOR_ID);

        String specJson = "{\"9780002\":\"Black\",\"9780003\":\"M\"}";
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, barcode, spec_json, spec_hash,
                   sale_price, market_price, weight_grams, status, sort_order, version)
                VALUES (?, ?, 'SKU_WRITE_EXISTING', 'BAR-EXISTING', ?, ?,
                        99.00, 129.00, 500, 'ENABLED', 0, 2)
                """, EXISTING_SKU_ID, PRODUCT_ID, specJson, sha256(specJson));
        jdbcTemplate.update("""
                INSERT INTO mall_sku_spec
                  (sku_id, attribute_id, option_code, value_text, sort_order)
                VALUES (?, ?, 'Black', 'Black', 0), (?, ?, NULL, 'M', 1)
                """, EXISTING_SKU_ID, COLOR_ATTRIBUTE_ID, EXISTING_SKU_ID, SIZE_ATTRIBUTE_ID);
    }

    @Test
    void createRequiresCatalogManageAndCreatesCanonicalSku() throws Exception {
        String request = createRequest("sku_write_new", "Silver", "L", 3);
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        .contentType("application/json")
                        .content(request))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read")))
                        .contentType("application/json")
                        .content(request))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        .with(manager())
                        .contentType("application/json")
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", Matchers.matchesPattern(
                        ".*/api/v1/admin/products/" + PRODUCT_ID + "/skus/[0-9]+")))
                .andExpect(jsonPath("$.data.mysqlVersion").value(4))
                .andExpect(jsonPath("$.data.skus.length()").value(2))
                .andExpect(jsonPath("$.data.skus[1].code").value("SKU_WRITE_NEW"))
                .andExpect(jsonPath("$.data.skus[1].specs.Color").value("Silver"))
                .andExpect(jsonPath("$.data.skus[1].price").value("109.90"))
                .andExpect(jsonPath("$.data.skus[1].onSale").value(true));
    }

    @Test
    void createRejectsDuplicateCombinationAndUnknownTemplateAttribute() throws Exception {
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        .with(manager())
                        .contentType("application/json")
                        .content(createRequest("SKU_WRITE_DUPLICATE", "Black", "M", 3)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        .with(manager())
                        .contentType("application/json")
                        .content("""
                                {
                                  "skuCode":"SKU_WRITE_UNKNOWN",
                                  "specs":[{"attributeId":999999999,"value":"Unknown"}],
                                  "salePrice":"1.00","weightGrams":0,"productVersion":3
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    @Test
    void replaceUsesSkuAndProductVersions() throws Exception {
        mockMvc.perform(put("/api/v1/admin/products/" + PRODUCT_ID
                        + "/skus/" + EXISTING_SKU_ID)
                        .with(manager())
                        .contentType("application/json")
                        .content(replaceRequest(2, 3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mysqlVersion").value(4))
                .andExpect(jsonPath("$.data.skus[0].code").value("SKU_WRITE_REPLACED"))
                .andExpect(jsonPath("$.data.skus[0].price").value("88.50"))
                .andExpect(jsonPath("$.data.skus[0].onSale").value(false))
                .andExpect(jsonPath("$.data.skus[0].version").value(3));

        mockMvc.perform(put("/api/v1/admin/products/" + PRODUCT_ID
                        + "/skus/" + EXISTING_SKU_ID)
                        .with(manager())
                        .contentType("application/json")
                        .content(replaceRequest(3, 3)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        mockMvc.perform(put("/api/v1/admin/products/" + PRODUCT_ID
                        + "/skus/" + EXISTING_SKU_ID)
                        .with(manager())
                        .contentType("application/json")
                        .content(replaceRequest(2, 4)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    @Test
    void disabledUntradedSkuCanBeSoftDeleted() throws Exception {
        jdbcTemplate.update("UPDATE mall_sku SET status = 'DISABLED' WHERE id = ?",
                EXISTING_SKU_ID);

        mockMvc.perform(delete("/api/v1/admin/products/" + PRODUCT_ID
                        + "/skus/" + EXISTING_SKU_ID)
                        .queryParam("version", "2")
                        .queryParam("productVersion", "3")
                        .with(manager()))
                .andExpect(status().isNoContent());

        Integer visible = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_sku WHERE id = ? AND deleted_at IS NULL",
                Integer.class,
                EXISTING_SKU_ID);
        org.assertj.core.api.Assertions.assertThat(visible).isZero();
    }

    @Test
    void tradedSkuCannotBeDeletedAndMustRemainDisabled() throws Exception {
        jdbcTemplate.update("UPDATE mall_sku SET status = 'DISABLED' WHERE id = ?",
                EXISTING_SKU_ID);
        insertOrderReference();

        mockMvc.perform(delete("/api/v1/admin/products/" + PRODUCT_ID
                        + "/skus/" + EXISTING_SKU_ID)
                        .queryParam("version", "2")
                        .queryParam("productVersion", "3")
                        .with(manager()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    @Test
    void onSaleProductRejectsSkuMutationUntilStateAndOutboxFlowExists() throws Exception {
        jdbcTemplate.update("UPDATE mall_product SET status = 'ON_SALE' WHERE id = ?", PRODUCT_ID);

        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/skus")
                        .with(manager())
                        .contentType("application/json")
                        .content(createRequest("SKU_WRITE_ON_SALE", "Silver", "L", 3)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    private void insertOrderReference() {
        jdbcTemplate.update("""
                INSERT INTO mall_order
                  (id, order_no, user_id, status, subtotal, discount_amount,
                   shipping_fee, payable_amount, paid_amount, idempotency_key,
                   request_hash, preview_token_hash)
                VALUES (?, 'SKU-WRITE-ORDER', ?, 'PENDING_PAYMENT', 99.00, 0.00,
                        0.00, 99.00, 0.00, 'sku-write-order-key',
                        UNHEX(SHA2('sku-write-request', 256)),
                        UNHEX(SHA2('sku-write-preview', 256)))
                """, ORDER_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_order_item
                  (id, order_id, product_id, sku_id, product_no_snapshot,
                   sku_code_snapshot, title_snapshot, spec_snapshot,
                   unit_price, quantity, discount_amount, line_amount)
                VALUES (?, ?, ?, ?, 'SKU_WRITE_PRODUCT', 'SKU_WRITE_EXISTING',
                        'SKU write product', JSON_OBJECT('Color', 'Black'),
                        99.00, 1, 0.00, 99.00)
                """, ORDER_ITEM_ID, ORDER_ID, PRODUCT_ID, EXISTING_SKU_ID);
    }

    private String createRequest(String skuCode, String color, String size, long productVersion) {
        return """
                {
                  "skuCode":"%s",
                  "barcode":" BAR-NEW ",
                  "specs":[
                    {"attributeId":%d,"value":"%s"},
                    {"attributeId":%d,"value":"%s"}
                  ],
                  "salePrice":"109.90",
                  "marketPrice":"129.00",
                  "weightGrams":450,
                  "enabled":true,
                  "sort":1,
                  "productVersion":%d
                }
                """.formatted(
                skuCode, COLOR_ATTRIBUTE_ID, color, SIZE_ATTRIBUTE_ID, size, productVersion);
    }

    private String replaceRequest(long version, long productVersion) {
        return """
                {
                  "skuCode":"sku_write_replaced",
                  "barcode":null,
                  "specs":[
                    {"attributeId":%d,"value":"Black"},
                    {"attributeId":%d,"value":"L"}
                  ],
                  "salePrice":"88.50",
                  "marketPrice":null,
                  "weightGrams":420,
                  "enabled":false,
                  "sort":2,
                  "version":%d,
                  "productVersion":%d
                }
                """.formatted(COLOR_ATTRIBUTE_ID, SIZE_ATTRIBUTE_ID, version, productVersion);
    }

    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor manager() {
        return jwt()
                .jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    private static byte[] sha256(String value) throws Exception {
        return MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
