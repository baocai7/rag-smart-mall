package com.example.smartmall.file;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.file.domain.ObjectUrlSigner;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.test.JwtTestKeys;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AdminProductFileIT {

    private static final long CATEGORY_ID = 9_770_001L;
    private static final long PRODUCT_ID = 9_770_002L;
    private static final long FILE_ID = 9_770_003L;
    private static final long MEDIA_ID = 9_770_004L;
    private static final long OPERATOR_ID = 9_770_005L;
    private static final URI SIGNED_URL = URI.create(
            "http://127.0.0.1:9000/smart-mall-admin-test/products/draft.png"
                    + "?X-Amz-Signature=test");
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_admin_product_file_it")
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

    @MockitoBean
    private ObjectUrlSigner urlSigner;

    @BeforeEach
    void resetState() {
        deleteTestData();
        insertFixtures();
        when(urlSigner.signGet(anyString(), anyString(), any(Duration.class)))
                .thenReturn(SIGNED_URL);
    }

    @Test
    void managedMediaRequiresPermissionAndAllowsDraftReferences() throws Exception {
        mockMvc.perform(get("/api/v1/files/" + FILE_ID + "/content"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/admin/files/" + FILE_ID + "/content"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/files/" + FILE_ID + "/content").with(jwt()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        mockMvc.perform(get("/api/v1/admin/files/" + FILE_ID + "/content")
                        .with(manager()))
                .andExpect(status().isTemporaryRedirect())
                .andExpect(header().string("Location", SIGNED_URL.toString()))
                .andExpect(header().string("Cache-Control", "no-store"));

        verify(urlSigner).signGet(
                "smart-mall-admin-test", "products/draft.png", Duration.ofMinutes(5));
    }

    @Test
    void managedMediaHidesInvalidAndUnreferencedFiles() throws Exception {
        mockMvc.perform(get("/api/v1/admin/files/not-an-id/content").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = ?", MEDIA_ID);
        mockMvc.perform(get("/api/v1/admin/files/" + FILE_ID + "/content")
                        .with(manager()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        verifyNoInteractions(urlSigner);
    }

    @Test
    void managedMediaFailsClosedWhenStorageIsUnavailable() throws Exception {
        when(urlSigner.signGet(anyString(), anyString(), any(Duration.class)))
                .thenThrow(new ApiException(
                        ErrorCode.DEPENDENCY_UNAVAILABLE,
                        "File storage is temporarily unavailable."));

        mockMvc.perform(get("/api/v1/admin/files/" + FILE_ID + "/content")
                        .with(manager()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ERR-009"));
    }

    private void insertFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_ADMIN_FILE_CATEGORY', 'Admin file category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'admin_file_operator', '$2a$12$test-only-unused-hash',
                        'Admin file operator', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user_role(user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'PRODUCT_OPERATOR'
                """, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-ADMIN-FILE-PRODUCT', ?, 'Draft file product', 'DRAFT', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OPERATOR_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-admin-test', 'products/draft.png', 'draft.png',
                        'image/png', 128, UNHEX(SHA2('admin-media-test', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, FILE_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, 'IMAGE', 1, 0, 'Draft image')
                """, MEDIA_ID, PRODUCT_ID, FILE_ID);
    }

    private void deleteTestData() {
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = ?", MEDIA_ID);
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
