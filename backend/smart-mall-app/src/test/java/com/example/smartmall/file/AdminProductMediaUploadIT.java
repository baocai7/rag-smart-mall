// 文件管理模块：模块边界。
package com.example.smartmall.file;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 jwt：Spring 接口或当前用户权限校验。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 multipart：Spring HTTP 或应用上下文测试支持。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
// 引入 jsonPath：Spring HTTP 或应用上下文测试支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status：业务状态。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 ProductMediaUploadService：校验文件名、大小、扩展名、MIME 和文件魔数，计算摘要后上传私有对象并维护失败补偿状态。
import com.example.smartmall.file.application.ProductMediaUploadService;
// 引入 JwtTestKeys：JwtTestKeys 提供的类型或方法支持。
import com.example.smartmall.test.JwtTestKeys;
// 引入 GetObjectArgs：MinIO 私有对象操作与签名参数。
import io.minio.GetObjectArgs;
// 引入 MakeBucketArgs：MinIO 私有对象操作与签名参数。
import io.minio.MakeBucketArgs;
// 引入 MinioClient：MinIO 私有对象操作与签名参数。
import io.minio.MinioClient;
// 引入 StandardCharsets：本地临时文件、字符编码及字节处理。
import java.nio.charset.StandardCharsets;
// 引入 MessageDigest：内容 SHA-256 摘要计算。
import java.security.MessageDigest;
// 引入 Base64：集合、可选值及数据校验。
import java.util.Base64;
// 引入 HexFormat：集合、可选值及数据校验。
import java.util.HexFormat;
// 引入 BeforeAll：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeAll;
// 引入 BeforeEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 Autowired：Autowired 提供的类型或方法支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 AutoConfigureMockMvc：Spring Boot 测试与动态配置支持。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 引入 SpringBootTest：Spring Boot 测试与动态配置支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 MockMultipartFile：MockMultipartFile 提供的类型或方法支持。
import org.springframework.mock.web.MockMultipartFile;
// 引入 SimpleGrantedAuthority：Spring 接口或当前用户权限校验。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 引入 DynamicPropertyRegistry：Spring HTTP 或应用上下文测试支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 DynamicPropertySource：Spring HTTP 或应用上下文测试支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入 MockMvc：Spring HTTP 或应用上下文测试支持。
import org.springframework.test.web.servlet.MockMvc;
// 引入 GenericContainer：隔离数据库或对象存储测试容器。
import org.testcontainers.containers.GenericContainer;
// 引入 MySQLContainer：隔离数据库或对象存储测试容器。
import org.testcontainers.containers.MySQLContainer;
// 引入 Wait：隔离数据库或对象存储测试容器。
import org.testcontainers.containers.wait.strategy.Wait;
// 引入 Container：隔离数据库或对象存储测试容器。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers：隔离数据库或对象存储测试容器。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入 DockerImageName：隔离数据库或对象存储测试容器。
import org.testcontainers.utility.DockerImageName;

// 装配应用上下文以验证真实 HTTP 或持久化协作。
@SpringBootTest
// 提供真实 Spring 路由与权限链的 HTTP 测试入口。
@AutoConfigureMockMvc
// 由测试框架管理隔离依赖容器。
@Testcontainers
// 验证AdminProductMediaUpload的正常路径、边界与失败保护。
class AdminProductMediaUploadIT {

    // 计算并保存 OPERATOR_ID（OPERATOR_ID）：9_810_001L。
    private static final long OPERATOR_ID = 9_810_001L;
    // 计算并保存 MINIO_ACCESS_KEY（MINIO_ACCESS_KEY）："media-upload-test"。
    private static final String MINIO_ACCESS_KEY = "media-upload-test";
    // 计算并保存 MINIO_SECRET_KEY（MINIO_SECRET_KEY）："media-upload-test-secret"。
    private static final String MINIO_SECRET_KEY = "media-upload-test-secret";
    // 计算并保存 MINIO_BUCKET（MINIO_BUCKET）："smart-mall-media-upload-it"。
    private static final String MINIO_BUCKET = "smart-mall-media-upload-it";
    // 计算并保存 ENCRYPTION_KEY（ENCRYPTION_KEY）：base64("0123456789abcdef0123456789abcdef")。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 计算并保存 HMAC_KEY（HMAC_KEY）：base64("abcdef0123456789abcdef0123456789")。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    // 声明当前集成测试使用的隔离容器。
    @Container
    // 建立 MYSQL（MYSQL）：MySQLContainer 数据。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 校验请求或文件内容并转换为业务可用的数据结构。
            DockerImageName.parse("mysql:8.0.36"))
            // 为当前测试容器使用独立业务数据库。
            .withDatabaseName("smart_mall_product_media_upload_it")
            // 配置隔离测试数据库使用的样本登录参数。
            .withUsername("smart_mall_test")
            // 配置隔离测试数据库使用的样本登录参数。
            .withPassword("smart_mall_test_password")
            // 指定隔离测试容器启动时需要的服务参数。
            .withCommand("--log-bin-trust-function-creators=1");

    // 声明当前集成测试使用的隔离容器。
    @Container
    // 建立 MINIO（MINIO）：GenericContainer 数据。
    private static final GenericContainer<?> MINIO = new GenericContainer<>(
            // 校验请求或文件内容并转换为业务可用的数据结构。
            DockerImageName.parse("minio/minio:RELEASE.2025-09-07T16-13-09Z"))
            // 向隔离 MinIO 测试容器传入本用例样本配置。
            .withEnv("MINIO_ROOT_USER", MINIO_ACCESS_KEY)
            // 向隔离 MinIO 测试容器传入本用例样本配置。
            .withEnv("MINIO_ROOT_PASSWORD", MINIO_SECRET_KEY)
            // 指定隔离测试容器启动时需要的服务参数。
            .withCommand("server", "/data")
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            .withExposedPorts(9000)
            // 使用 Wait 的 forHttp 处理当前参数，结果用于本段业务约束校验。
            .waitingFor(Wait.forHttp("/minio/health/ready").forPort(9000).forStatusCode(200));

    // 声明 minioClient，承载当前方法或结果结构的对应业务数据。
    private static MinioClient minioClient;

    // 在测试启动时注册容器相关动态配置。
    @DynamicPropertySource
    // 把测试容器连接信息注册到 Spring 动态配置。
    static void registerProperties(DynamicPropertyRegistry registry) {
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("spring.data.redis.port", () -> 1);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.infrastructure.minio.enabled", () -> "true");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.infrastructure.minio.endpoint", AdminProductMediaUploadIT::endpoint);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.infrastructure.minio.access-key", () -> MINIO_ACCESS_KEY);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.infrastructure.minio.secret-key", () -> MINIO_SECRET_KEY);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.infrastructure.minio.bucket", () -> MINIO_BUCKET);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("management.health.redis.enabled", () -> "false");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    // 本测试类执行前准备共享容器或样本。
    @BeforeAll
    // 创建测试使用的隔离 MinIO 桶。
    static void createBucket() throws Exception {
        // 更新 minioClient（minioClient）为MinioClient.builder()。
        minioClient = MinioClient.builder()
                // 指定 MinIO 服务端地址。
                .endpoint(endpoint())
                // 从已注入配置设置 MinIO 认证参数；此处不记录参数值。
                .credentials(MINIO_ACCESS_KEY, MINIO_SECRET_KEY)
                // 完成当前请求参数或 HTTP 响应对象的构造。
                .build();
        // 使用 minioClient 的 makeBucket 处理当前参数，结果用于本段业务约束校验。
        minioClient.makeBucket(MakeBucketArgs.builder().bucket(MINIO_BUCKET).build());
    }

    // 由 Spring 选择并注入构造依赖。
    @Autowired
    // 声明 mockMvc，承载当前方法或结果结构的对应业务数据。
    private MockMvc mockMvc;

    // 由 Spring 选择并注入构造依赖。
    @Autowired
    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private JdbcTemplate jdbcTemplate;

    // 每个测试前建立本场景独立初始状态。
    @BeforeEach
    // 在测试准备阶段恢复数据库或模拟存储状态。
    void resetState() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE created_by = ?", OPERATOR_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        // 按身份和预期状态条件更新 sys_user，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'media_upload_operator', '$2a$12$test-only-unused-hash',
                        'Media upload operator', 'ACTIVE')
                """, OPERATOR_ID);
        // 按身份和预期状态条件更新 sys_user_role、sys_role，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role(user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'PRODUCT_OPERATOR'
                """, OPERATOR_ID);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 uploadRequiresPermissionAndPersistsVerifiedPrivateObject：当前数据库权限决定是否允许操作。
    void uploadRequiresPermissionAndPersistsVerifiedPrivateObject() throws Exception {
        // 计算并保存 file（文件数据）：png("cover.png", "image/png")。
        MockMultipartFile file = png("cover.png", "image/png");

        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(multipart("/api/v1/admin/files/product-media").file(file))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnauthorized());

        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        // 将本场景指定文件名、MIME 和实际内容的样本绑定到 multipart 请求。
                        .file(file)
                        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                        .with(jwt()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isForbidden())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 计算并保存 expectedSha（expectedSha）：sha256(pngBytes())（文件内容 SHA-256 摘要）。
        String expectedSha = sha256(pngBytes());
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        // 将本场景指定文件名、MIME 和实际内容的样本绑定到 multipart 请求。
                        .file(file)
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isCreated())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.originalName").value("cover.png"))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.contentType").value("image/png"))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.sizeBytes").value(pngBytes().length))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.sha256").value(expectedSha))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        // 从 sys_file_object 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        FileRow row = jdbcTemplate.queryForObject("""
                SELECT id, bucket, object_key, content_type, size_bytes, HEX(sha256) AS sha256,
                       status, created_by
                FROM sys_file_object WHERE created_by = ?
                """, (resultSet, rowNumber) -> new FileRow(
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("id"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("bucket"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("object_key"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("content_type"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("size_bytes"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("sha256"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("status"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("created_by")), OPERATOR_ID);
        // 检查数据库行，下方断言限定预期状态或数据。
        assertThat(row).isNotNull();
        // 检查数据库行的私有对象存储桶；要求精确等于 MINIO_BUCKET。
        assertThat(row.bucket()).isEqualTo(MINIO_BUCKET);
        // 检查数据库行的桶内对象路径，下方断言限定预期状态或数据。
        assertThat(row.objectKey()).startsWith("product-media/").endsWith(".png");
        // 检查数据库行的文件 MIME 类型；要求精确等于 "image/png"。
        assertThat(row.contentType()).isEqualTo("image/png");
        // 检查数据库行的文件字节数；要求精确等于 pngBytes().length。
        assertThat(row.sizeBytes()).isEqualTo(pngBytes().length);
        // 检查数据库行的文件内容 SHA-256 摘要；要求精确等于 expectedSha.toUpperCase()。
        assertThat(row.sha256()).isEqualTo(expectedSha.toUpperCase());
        // 检查数据库行的业务状态；要求精确等于 "ACTIVE"。
        assertThat(row.status()).isEqualTo("ACTIVE");
        // 检查数据库行的创建用户标识；要求精确等于 OPERATOR_ID。
        assertThat(row.createdBy()).isEqualTo(OPERATOR_ID);

        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (var object = minioClient.getObject(GetObjectArgs.builder()
                // 限定本次 MinIO 操作的私有存储桶。
                .bucket(row.bucket()).object(row.objectKey()).build())) {
            // 检查object.readAllBytes()；要求精确等于 pngBytes()。
            assertThat(object.readAllBytes()).isEqualTo(pngBytes());
        }
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 mismatchedExtensionDeclaredMimeAndContentSignatureAreRejected：不满足约束的输入或状态被拒绝。
    void mismatchedExtensionDeclaredMimeAndContentSignatureAreRejected() throws Exception {
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        // 将本场景指定文件名、MIME 和实际内容的样本绑定到 multipart 请求。
                        .file(png("cover.jpg", "image/png"))
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnprocessableEntity())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 建立 falsePng（falsePng）：含文件名、MIME 及实际字节的上传样本。
        MockMultipartFile falsePng = new MockMultipartFile(
                // 为当前构造或调用提供文件数据、模拟调用参数。
                "file", "cover.png", "image/png", "not-a-png".getBytes(StandardCharsets.UTF_8));
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        // 将本场景指定文件名、MIME 和实际内容的样本绑定到 multipart 请求。
                        .file(falsePng)
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnprocessableEntity())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_file_object WHERE created_by = ?",
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                Integer.class,
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                OPERATOR_ID)).isZero();
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 unsafeFilenameAndOversizedPayloadAreRejected：不满足约束的输入或状态被拒绝。
    void unsafeFilenameAndOversizedPayloadAreRejected() throws Exception {
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        // 将本场景指定文件名、MIME 和实际内容的样本绑定到 multipart 请求。
                        .file(png("../cover.png", "image/png"))
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnprocessableEntity())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 建立 oversized（oversized）：字节缓冲区。
        byte[] oversized = new byte[(int) ProductMediaUploadService.MAX_SIZE_BYTES + 1];
        // 只复制已读到且属于目标缓冲区范围的文件头字节。
        System.arraycopy(pngBytes(), 0, oversized, 0, pngBytes().length);
        // 建立 oversizedFile（oversizedFile）：含文件名、MIME 及实际字节的上传样本。
        MockMultipartFile oversizedFile = new MockMultipartFile(
                // 为当前构造或调用提供文件数据。
                "file", "large.png", "image/png", oversized);
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        // 将本场景指定文件名、MIME 和实际内容的样本绑定到 multipart 请求。
                        .file(oversizedFile)
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnprocessableEntity())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 missingMultipartFileIsValidationFailure：故障保持明确错误与可恢复状态。
    void missingMultipartFileIsValidationFailure() throws Exception {
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(multipart("/api/v1/admin/files/product-media").with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isBadRequest())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    // 构造带指定权限声明的管理员测试身份。
    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        // 返回将标识转换为十进制文本。
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                // 设置测试身份的缓存权限声明，继续验证数据库实时授权是否优先。
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    // 构造带指定文件名和 MIME 的 PNG 上传样本。
    private MockMultipartFile png(String filename, String contentType) {
        // 返回含文件名、MIME 及实际字节的上传样本。
        return new MockMultipartFile("file", filename, contentType, pngBytes());
    }

    // 返回包含合法 PNG 文件头的测试字节样本。
    private byte[] pngBytes() {
        // 返回字节缓冲区。
        return new byte[] {
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a,
            // 声明 0x00，承载当前方法或结果结构的对应业务数据。
            0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52
        }
        ;
    }

    // 创建 SHA-256 摘要计算器，算法缺失时作为运行环境错误处理。
    private String sha256(byte[] bytes) throws Exception {
        // 返回将摘要字节转成十六进制文本。
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    // 读取或构造隔离 MinIO 测试端点。
    private static String endpoint() {
        // 返回"http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000)。
        return "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000);
    }

    // 把固定测试字节编码为 Base64 配置样本。
    private static String base64(String value) {
        // 返回Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8))（待校验值）。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    // 当前所有者文件的完整元数据快照。
    private record FileRow(
            // 声明或接收 id：记录标识。
            long id,
            // 声明或接收 bucket：私有对象存储桶。
            String bucket,
            // 声明或接收 objectKey：桶内对象路径。
            String objectKey,
            // 声明或接收 contentType：文件 MIME 类型。
            String contentType,
            // 声明或接收 sizeBytes：文件字节数。
            long sizeBytes,
            // 声明或接收 sha256：文件内容 SHA-256 摘要。
            String sha256,
            // 声明或接收 status：业务状态。
            String status,
            // 声明或接收 createdBy：创建用户标识。
            long createdBy) {
    }
}
