package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.file.application.ProductMediaUploadService;
import com.example.smartmall.test.JwtTestKeys;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AdminProductMediaUploadIT {

    private static final long OPERATOR_ID = 9_810_001L;
    private static final String MINIO_ACCESS_KEY = "media-upload-test";
    private static final String MINIO_SECRET_KEY = "media-upload-test-secret";
    private static final String MINIO_BUCKET = "smart-mall-media-upload-it";
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_product_media_upload_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    @Container
    private static final GenericContainer<?> MINIO = new GenericContainer<>(
            DockerImageName.parse("minio/minio:RELEASE.2025-09-07T16-13-09Z"))
            .withEnv("MINIO_ROOT_USER", MINIO_ACCESS_KEY)
            .withEnv("MINIO_ROOT_PASSWORD", MINIO_SECRET_KEY)
            .withCommand("server", "/data")
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/ready").forPort(9000).forStatusCode(200));

    private static MinioClient minioClient;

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
        registry.add("smart-mall.infrastructure.minio.enabled", () -> "true");
        registry.add("smart-mall.infrastructure.minio.endpoint", AdminProductMediaUploadIT::endpoint);
        registry.add("smart-mall.infrastructure.minio.access-key", () -> MINIO_ACCESS_KEY);
        registry.add("smart-mall.infrastructure.minio.secret-key", () -> MINIO_SECRET_KEY);
        registry.add("smart-mall.infrastructure.minio.bucket", () -> MINIO_BUCKET);
        registry.add("management.health.redis.enabled", () -> "false");
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    @BeforeAll
    static void createBucket() throws Exception {
        minioClient = MinioClient.builder()
                .endpoint(endpoint())
                .credentials(MINIO_ACCESS_KEY, MINIO_SECRET_KEY)
                .build();
        minioClient.makeBucket(MakeBucketArgs.builder().bucket(MINIO_BUCKET).build());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetState() {
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE created_by = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'media_upload_operator', '$2a$12$test-only-unused-hash',
                        'Media upload operator', 'ACTIVE')
                """, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user_role(user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'PRODUCT_OPERATOR'
                """, OPERATOR_ID);
    }

    @Test
    void uploadRequiresPermissionAndPersistsVerifiedPrivateObject() throws Exception {
        MockMultipartFile file = png("cover.png", "image/png");

        mockMvc.perform(multipart("/api/v1/admin/files/product-media").file(file))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        .file(file)
                        .with(jwt()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        String expectedSha = sha256(pngBytes());
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        .file(file)
                        .with(manager()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.originalName").value("cover.png"))
                .andExpect(jsonPath("$.data.contentType").value("image/png"))
                .andExpect(jsonPath("$.data.sizeBytes").value(pngBytes().length))
                .andExpect(jsonPath("$.data.sha256").value(expectedSha))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        FileRow row = jdbcTemplate.queryForObject("""
                SELECT id, bucket, object_key, content_type, size_bytes, HEX(sha256) AS sha256,
                       status, created_by
                FROM sys_file_object WHERE created_by = ?
                """, (resultSet, rowNumber) -> new FileRow(
                resultSet.getLong("id"),
                resultSet.getString("bucket"),
                resultSet.getString("object_key"),
                resultSet.getString("content_type"),
                resultSet.getLong("size_bytes"),
                resultSet.getString("sha256"),
                resultSet.getString("status"),
                resultSet.getLong("created_by")), OPERATOR_ID);
        assertThat(row).isNotNull();
        assertThat(row.bucket()).isEqualTo(MINIO_BUCKET);
        assertThat(row.objectKey()).startsWith("product-media/").endsWith(".png");
        assertThat(row.contentType()).isEqualTo("image/png");
        assertThat(row.sizeBytes()).isEqualTo(pngBytes().length);
        assertThat(row.sha256()).isEqualTo(expectedSha.toUpperCase());
        assertThat(row.status()).isEqualTo("ACTIVE");
        assertThat(row.createdBy()).isEqualTo(OPERATOR_ID);

        try (var object = minioClient.getObject(GetObjectArgs.builder()
                .bucket(row.bucket()).object(row.objectKey()).build())) {
            assertThat(object.readAllBytes()).isEqualTo(pngBytes());
        }
    }

    @Test
    void mismatchedExtensionDeclaredMimeAndContentSignatureAreRejected() throws Exception {
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        .file(png("cover.jpg", "image/png"))
                        .with(manager()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));

        MockMultipartFile falsePng = new MockMultipartFile(
                "file", "cover.png", "image/png", "not-a-png".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        .file(falsePng)
                        .with(manager()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_file_object WHERE created_by = ?",
                Integer.class,
                OPERATOR_ID)).isZero();
    }

    @Test
    void unsafeFilenameAndOversizedPayloadAreRejected() throws Exception {
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        .file(png("../cover.png", "image/png"))
                        .with(manager()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));

        byte[] oversized = new byte[(int) ProductMediaUploadService.MAX_SIZE_BYTES + 1];
        System.arraycopy(pngBytes(), 0, oversized, 0, pngBytes().length);
        MockMultipartFile oversizedFile = new MockMultipartFile(
                "file", "large.png", "image/png", oversized);
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        .file(oversizedFile)
                        .with(manager()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    @Test
    void missingMultipartFileIsValidationFailure() throws Exception {
        mockMvc.perform(multipart("/api/v1/admin/files/product-media").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    private MockMultipartFile png(String filename, String contentType) {
        return new MockMultipartFile("file", filename, contentType, pngBytes());
    }

    private byte[] pngBytes() {
        return new byte[] {
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a,
            0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52
        };
    }

    private String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static String endpoint() {
        return "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000);
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private record FileRow(
            long id,
            String bucket,
            String objectKey,
            String contentType,
            long sizeBytes,
            String sha256,
            String status,
            long createdBy) {
    }
}
