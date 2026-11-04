package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
class AdminProductStatusIT {

    private static final long CATEGORY_ID = 9_830_001L;
    private static final long OPERATOR_ID = 9_830_002L;
    private static final long PRODUCT_ID = 9_830_003L;
    private static final long SKU_ID = 9_830_004L;
    private static final long FILE_ID = 9_830_005L;
    private static final long MEDIA_ID = 9_830_006L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_admin_product_status_it")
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
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_fail_product_status_outbox");
        jdbcTemplate.update("DELETE FROM sys_audit_log WHERE target_type = 'MALL_PRODUCT' AND target_id = ?",
                Long.toUnsignedString(PRODUCT_ID));
        jdbcTemplate.update("DELETE FROM ops_outbox_event WHERE aggregate_type = 'PRODUCT' AND aggregate_id = ?",
                PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE product_id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE product_id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);

        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'product_status_operator', '$2a$12$test-only-unused-hash',
                        'Product status operator', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user_role(user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'PRODUCT_OPERATOR'
                """, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, sort_order, status)
                VALUES (?, NULL, 'STATUS_CATEGORY', 'Status category', 1, '/', 1, 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, version, created_by, updated_by)
                VALUES (?, 'STATUS_PRODUCT', ?, 'Status product', 'DRAFT', 0, ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OPERATOR_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, version)
                VALUES (?, ?, 'STATUS_SKU', JSON_OBJECT(), UNHEX(SHA2('status-sku', 256)),
                        99.00, 'ENABLED', 0)
                """, SKU_ID, PRODUCT_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'status-it', 'product-media/status/main.png', 'main.png',
                        'image/png', 8, UNHEX(SHA2('status-image', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, FILE_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, 'IMAGE', 1, 0, 'Main image')
                """, MEDIA_ID, PRODUCT_ID, FILE_ID);
    }

    @Test
    void statusChangeRequiresAuthenticationAndCatalogPermission() throws Exception {
        mockMvc.perform(statusChange("PENDING_REVIEW", 0))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(statusChange("PENDING_REVIEW", 0)
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void fullLifecycleWritesVersionedOutboxAndAuditAndControlsPublicVisibility() throws Exception {
        mockMvc.perform(statusChange("PENDING_REVIEW", 0).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.product.status").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.data.product.mysqlVersion").value(1))
                .andExpect(jsonPath("$.data.outboxEventId").value(
                        Matchers.matchesPattern("[0-9A-HJKMNP-TV-Z]{26}")));

        mockMvc.perform(statusChange("ON_SALE", 1).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.product.status").value("ON_SALE"))
                .andExpect(jsonPath("$.data.product.mysqlVersion").value(2))
                .andExpect(jsonPath("$.data.product.publishedAt").isNotEmpty());

        mockMvc.perform(get("/api/v1/products/" + PRODUCT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(Long.toString(PRODUCT_ID)));

        mockMvc.perform(statusChange("OFF_SALE", 2).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.product.status").value("OFF_SALE"))
                .andExpect(jsonPath("$.data.product.mysqlVersion").value(3));

        mockMvc.perform(get("/api/v1/products/" + PRODUCT_ID))
                .andExpect(status().isNotFound());

        assertThat(jdbcTemplate.queryForList("""
                SELECT aggregate_version, event_type, status,
                       JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.status')) AS product_status
                FROM ops_outbox_event
                WHERE aggregate_type = 'PRODUCT' AND aggregate_id = ?
                ORDER BY aggregate_version
                """, PRODUCT_ID))
                .extracting(
                        row -> ((Number) row.get("aggregate_version")).longValue(),
                        row -> row.get("event_type"),
                        row -> row.get("status"),
                        row -> row.get("product_status"))
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1L, "PRODUCT_DELETE", "NEW", "PENDING_REVIEW"),
                        org.assertj.core.groups.Tuple.tuple(2L, "PRODUCT_UPSERT", "NEW", "ON_SALE"),
                        org.assertj.core.groups.Tuple.tuple(3L, "PRODUCT_DELETE", "NEW", "OFF_SALE"));

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_audit_log
                WHERE target_type = 'MALL_PRODUCT' AND target_id = ?
                  AND action_code = 'PRODUCT_STATUS_CHANGED'
                  AND actor_role_code = 'PRODUCT_OPERATOR'
                """, Integer.class, Long.toUnsignedString(PRODUCT_ID))).isEqualTo(3);
    }

    @Test
    void invalidTransitionAndStaleVersionDoNotCreateExtraEvents() throws Exception {
        mockMvc.perform(statusChange("ON_SALE", 0).with(manager()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));

        mockMvc.perform(statusChange("PENDING_REVIEW", 0).with(manager()))
                .andExpect(status().isOk());

        mockMvc.perform(statusChange("ON_SALE", 0).with(manager()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(outboxCount()).isEqualTo(1);
        assertThat(auditCount()).isEqualTo(1);
    }

    @Test
    void publicationRequiresEnabledCategoryActiveMainImageAndEnabledSku() throws Exception {
        mockMvc.perform(statusChange("PENDING_REVIEW", 0).with(manager()))
                .andExpect(status().isOk());
        jdbcTemplate.update("UPDATE mall_category SET status = 'DISABLED' WHERE id = ?", CATEGORY_ID);
        jdbcTemplate.update("UPDATE sys_file_object SET status = 'FAILED' WHERE id = ?", FILE_ID);
        jdbcTemplate.update("UPDATE mall_sku SET status = 'DISABLED' WHERE id = ?", SKU_ID);

        mockMvc.perform(statusChange("ON_SALE", 1).with(manager()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message", Matchers.containsString("category must be enabled")))
                .andExpect(jsonPath("$.message", Matchers.containsString("active main image")))
                .andExpect(jsonPath("$.message", Matchers.containsString("enabled SKU")));

        assertThat(productStatus()).isEqualTo("PENDING_REVIEW");
        assertThat(productVersion()).isEqualTo(1);
        assertThat(outboxCount()).isEqualTo(1);
    }

    @Test
    void offSaleProductMustReturnToReviewBeforeRepublish() throws Exception {
        changeSuccessfully("PENDING_REVIEW", 0);
        changeSuccessfully("ON_SALE", 1);
        changeSuccessfully("OFF_SALE", 2);

        mockMvc.perform(statusChange("ON_SALE", 3).with(manager()))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(statusChange("PENDING_REVIEW", 3).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.product.mysqlVersion").value(4));
    }

    @Test
    void outboxFailureRollsBackProductStatusAndAudit() throws Exception {
        jdbcTemplate.execute("""
                CREATE TRIGGER test_fail_product_status_outbox
                BEFORE INSERT ON ops_outbox_event
                FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test outbox failure'
                """);
        try {
            mockMvc.perform(statusChange("PENDING_REVIEW", 0).with(manager()))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("ERR-009"));
        } finally {
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_fail_product_status_outbox");
        }

        assertThat(productStatus()).isEqualTo("DRAFT");
        assertThat(productVersion()).isZero();
        assertThat(outboxCount()).isZero();
        assertThat(auditCount()).isZero();
    }

    private void changeSuccessfully(String targetStatus, long version) throws Exception {
        mockMvc.perform(statusChange(targetStatus, version).with(manager()))
                .andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder statusChange(
            String targetStatus, long version) {
        return patch("/api/v1/admin/products/" + PRODUCT_ID + "/status")
                .contentType("application/json")
                .content("""
                        {"status":"%s","version":%d}
                        """.formatted(targetStatus, version));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                .authorities(
                        new SimpleGrantedAuthority("catalog:manage"),
                        new SimpleGrantedAuthority("ROLE_PRODUCT_OPERATOR"));
    }

    private String productStatus() {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM mall_product WHERE id = ?", String.class, PRODUCT_ID);
    }

    private int productVersion() {
        return jdbcTemplate.queryForObject(
                "SELECT version FROM mall_product WHERE id = ?", Integer.class, PRODUCT_ID);
    }

    private int outboxCount() {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM ops_outbox_event
                WHERE aggregate_type = 'PRODUCT' AND aggregate_id = ?
                """, Integer.class, PRODUCT_ID);
    }

    private int auditCount() {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_audit_log
                WHERE target_type = 'MALL_PRODUCT' AND target_id = ?
                """, Integer.class, Long.toUnsignedString(PRODUCT_ID));
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
