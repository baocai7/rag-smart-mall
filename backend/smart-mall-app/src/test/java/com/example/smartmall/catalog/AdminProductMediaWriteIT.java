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
class AdminProductMediaWriteIT {

    private static final long CATEGORY_ID = 9_790_001L;
    private static final long OPERATOR_ID = 9_790_002L;
    private static final long PRODUCT_ID = 9_790_010L;
    private static final long MAIN_FILE_ID = 9_790_020L;
    private static final long SECOND_FILE_ID = 9_790_021L;
    private static final long PDF_FILE_ID = 9_790_022L;
    private static final long INACTIVE_FILE_ID = 9_790_023L;
    private static final long MAIN_MEDIA_ID = 9_790_030L;
    private static final long SECOND_MEDIA_ID = 9_790_031L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_admin_product_media_write_it")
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
        deleteFixtures();
        insertFixtures();
    }

    @Test
    void createRequiresPermissionAndAtomicallySwitchesMainImage() throws Exception {
        String request = createRequest(SECOND_FILE_ID, "IMAGE", true, 1, "New cover", 4);

        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location",
                        "http://localhost/api/v1/admin/products/" + PRODUCT_ID
                                + "/media/" + SECOND_FILE_ID))
                .andExpect(jsonPath("$.data.mysqlVersion").value(5))
                .andExpect(jsonPath("$.data.media[0].fileId")
                        .value(Long.toString(SECOND_FILE_ID)))
                .andExpect(jsonPath("$.data.media[0].main").value(true))
                .andExpect(jsonPath("$.data.media[1].fileId")
                        .value(Long.toString(MAIN_FILE_ID)))
                .andExpect(jsonPath("$.data.media[1].main").value(false));

        assertCount("SELECT COUNT(*) FROM mall_product_media WHERE product_id = ?", 2, PRODUCT_ID);
        assertCount("SELECT COUNT(*) FROM mall_product_media WHERE product_id = ? AND is_main = 1",
                1, PRODUCT_ID);
        assertCount("SELECT COUNT(*) FROM mall_product WHERE id = ? AND version = 5", 1, PRODUCT_ID);
    }

    @Test
    void replaceUpdatesOrderAltTextAndMainSelection() throws Exception {
        insertSecondAssociation();

        mockMvc.perform(put("/api/v1/admin/products/" + PRODUCT_ID
                        + "/media/" + SECOND_FILE_ID)
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "mediaType":"image",
                                  "main":true,
                                  "sort":0,
                                  "altText":"  Replacement cover  ",
                                  "productVersion":4
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mysqlVersion").value(5))
                .andExpect(jsonPath("$.data.media[0].fileId")
                        .value(Long.toString(SECOND_FILE_ID)))
                .andExpect(jsonPath("$.data.media[0].altText").value("Replacement cover"));

        assertCount("SELECT COUNT(*) FROM mall_product_media WHERE product_id = ? AND is_main = 1",
                1, PRODUCT_ID);
        assertCount("SELECT COUNT(*) FROM mall_product_media WHERE product_id = ? AND file_id = ?"
                        + " AND is_main = 1 AND sort_order = 0 AND alt_text = 'Replacement cover'",
                1, PRODUCT_ID, SECOND_FILE_ID);
    }

    @Test
    void deleteOnlyRemovesAssociationAndPreservesFileObject() throws Exception {
        insertSecondAssociation();

        mockMvc.perform(delete("/api/v1/admin/products/" + PRODUCT_ID
                        + "/media/" + SECOND_FILE_ID)
                        .queryParam("productVersion", "4")
                        .with(manager()))
                .andExpect(status().isNoContent());

        assertCount("SELECT COUNT(*) FROM mall_product_media WHERE product_id = ? AND file_id = ?",
                0, PRODUCT_ID, SECOND_FILE_ID);
        assertCount("SELECT COUNT(*) FROM sys_file_object WHERE id = ? AND status = 'ACTIVE'",
                1, SECOND_FILE_ID);
        assertCount("SELECT COUNT(*) FROM mall_product WHERE id = ? AND version = 5", 1, PRODUCT_ID);
    }

    @Test
    void invalidFileTypeInactiveFileAndDuplicateAssociationAreRejected() throws Exception {
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(INACTIVE_FILE_ID, "IMAGE", false, 1, null, 4)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(SECOND_FILE_ID, "DOCUMENT", false, 1, null, 4)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(MAIN_FILE_ID, "IMAGE", true, 0, null, 4)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertCount("SELECT COUNT(*) FROM mall_product WHERE id = ? AND version = 4", 1, PRODUCT_ID);
    }

    @Test
    void staleVersionAndOnSaleProductAreRejected() throws Exception {
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(SECOND_FILE_ID, "IMAGE", false, 1, null, 3)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        jdbcTemplate.update("UPDATE mall_product SET status = 'ON_SALE' WHERE id = ?", PRODUCT_ID);
        mockMvc.perform(post("/api/v1/admin/products/" + PRODUCT_ID + "/media")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(SECOND_FILE_ID, "IMAGE", false, 1, null, 4)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    private String createRequest(long fileId, String type, boolean main, int sort,
            String altText, long productVersion) {
        String alt = altText == null ? "null" : "\"" + altText + "\"";
        return """
                {
                  "fileId":"%d",
                  "mediaType":"%s",
                  "main":%s,
                  "sort":%d,
                  "altText":%s,
                  "productVersion":%d
                }
                """.formatted(fileId, type, main, sort, alt, productVersion);
    }

    private void insertFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_category (id, category_code, name, level, path, status)
                VALUES (?, 'MEDIA_WRITE_CATEGORY', 'Media write category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'media_write_operator', '$2a$12$test-only-unused-hash',
                        'Media write operator', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, version, created_by, updated_by)
                VALUES (?, 'MEDIA-WRITE-PRODUCT', ?, 'Media write product', 'DRAFT', 4, ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OPERATOR_ID, OPERATOR_ID);
        insertFile(MAIN_FILE_ID, "main.png", "image/png", "ACTIVE");
        insertFile(SECOND_FILE_ID, "second.webp", "image/webp", "ACTIVE");
        insertFile(PDF_FILE_ID, "manual.pdf", "application/pdf", "ACTIVE");
        insertFile(INACTIVE_FILE_ID, "inactive.png", "image/png", "FAILED");
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, 'IMAGE', 1, 0, 'Current cover')
                """, MAIN_MEDIA_ID, PRODUCT_ID, MAIN_FILE_ID);
    }

    private void insertFile(long id, String name, String contentType, String status) {
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-media-test', ?, ?, ?, 128,
                        UNHEX(SHA2(?, 256)), 'PRODUCT_MEDIA', ?, ?)
                """, id, "products/" + name, name, contentType, name, status, OPERATOR_ID);
    }

    private void insertSecondAssociation() {
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, 'IMAGE', 0, 5, 'Second image')
                """, SECOND_MEDIA_ID, PRODUCT_ID, SECOND_FILE_ID);
    }

    private void deleteFixtures() {
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE product_id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id BETWEEN ? AND ?",
                MAIN_FILE_ID, INACTIVE_FILE_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
    }

    private void assertCount(String sql, int expected, Object... args) {
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, args);
        org.assertj.core.api.Assertions.assertThat(count).isEqualTo(expected);
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
