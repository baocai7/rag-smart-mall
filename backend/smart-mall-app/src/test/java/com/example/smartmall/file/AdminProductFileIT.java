// 文件管理模块：模块边界。
package com.example.smartmall.file;

// 引入 any：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 anyString：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;
// 引入 verifyNoInteractions：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;
// 引入 jwt：Spring 接口或当前用户权限校验。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 get：打开私有对象输入流，调用者负责关闭。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 header：Spring HTTP 或应用上下文测试支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 引入 jsonPath：Spring HTTP 或应用上下文测试支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status：业务状态。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 ObjectUrlSigner：为私有对象生成限时访问地址的端口。
import com.example.smartmall.file.domain.ObjectUrlSigner;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 JwtTestKeys：JwtTestKeys 提供的类型或方法支持。
import com.example.smartmall.test.JwtTestKeys;
// 引入 URI：URI 提供的类型或方法支持。
import java.net.URI;
// 引入 StandardCharsets：本地临时文件、字符编码及字节处理。
import java.nio.charset.StandardCharsets;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 Base64：集合、可选值及数据校验。
import java.util.Base64;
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
// 引入 SimpleGrantedAuthority：Spring 接口或当前用户权限校验。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 引入 DynamicPropertyRegistry：Spring HTTP 或应用上下文测试支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 DynamicPropertySource：Spring HTTP 或应用上下文测试支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入 MockitoBean：Spring HTTP 或应用上下文测试支持。
import org.springframework.test.context.bean.override.mockito.MockitoBean;
// 引入 MockMvc：Spring HTTP 或应用上下文测试支持。
import org.springframework.test.web.servlet.MockMvc;
// 引入 MySQLContainer：隔离数据库或对象存储测试容器。
import org.testcontainers.containers.MySQLContainer;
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
// 验证AdminProductFile的正常路径、边界与失败保护。
class AdminProductFileIT {

    // 计算并保存 CATEGORY_ID（CATEGORY_ID）：9_770_001L。
    private static final long CATEGORY_ID = 9_770_001L;
    // 计算并保存 PRODUCT_ID（PRODUCT_ID）：9_770_002L。
    private static final long PRODUCT_ID = 9_770_002L;
    // 计算并保存 FILE_ID（FILE_ID）：9_770_003L。
    private static final long FILE_ID = 9_770_003L;
    // 计算并保存 MEDIA_ID（MEDIA_ID）：9_770_004L。
    private static final long MEDIA_ID = 9_770_004L;
    // 计算并保存 OPERATOR_ID（OPERATOR_ID）：9_770_005L。
    private static final long OPERATOR_ID = 9_770_005L;
    // 计算并保存 SIGNED_URL（SIGNED_URL）：校验基础字段和当前权限后创建知识源并写审计。
    private static final URI SIGNED_URL = URI.create(
            "http://127.0.0.1:9000/smart-mall-admin-test/products/draft.png"
                    // 为模拟签名地址添加固定测试签名参数，便于核对重定向。
                    + "?X-Amz-Signature=test");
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
            .withDatabaseName("smart_mall_admin_product_file_it")
            // 配置隔离测试数据库使用的样本登录参数。
            .withUsername("smart_mall_test")
            // 配置隔离测试数据库使用的样本登录参数。
            .withPassword("smart_mall_test_password")
            // 指定隔离测试容器启动时需要的服务参数。
            .withCommand("--log-bin-trust-function-creators=1");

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
        registry.add("management.health.redis.enabled", () -> "false");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    // 由 Spring 选择并注入构造依赖。
    @Autowired
    // 声明 mockMvc，承载当前方法或结果结构的对应业务数据。
    private MockMvc mockMvc;

    // 由 Spring 选择并注入构造依赖。
    @Autowired
    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private JdbcTemplate jdbcTemplate;

    // 把外部依赖替换为可控制的模拟对象。
    @MockitoBean
    // 声明或接收 urlSigner：临时下载地址签名器。
    private ObjectUrlSigner urlSigner;

    // 每个测试前建立本场景独立初始状态。
    @BeforeEach
    // 在测试准备阶段恢复数据库或模拟存储状态。
    void resetState() {
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        deleteTestData();
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        insertFixtures();
        // 模拟 按给定有效期生成私有对象 GET 签名地址。
        when(urlSigner.signGet(anyString(), anyString(), any(Duration.class)))
                // 设置上述模拟调用的返回值、失败或阶段回调，用于验证当前业务分支。
                .thenReturn(SIGNED_URL);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 managedMediaRequiresPermissionAndAllowsDraftReferences：当前数据库权限决定是否允许操作。
    void managedMediaRequiresPermissionAndAllowsDraftReferences() throws Exception {
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/files/" + FILE_ID + "/content"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isNotFound());

        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/files/" + FILE_ID + "/content"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnauthorized());

        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/files/" + FILE_ID + "/content").with(jwt()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isForbidden())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/files/" + FILE_ID + "/content")
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isTemporaryRedirect())
                // 核对响应头，保证重定向或禁止缓存等对外行为符合约定。
                .andExpect(header().string("Location", SIGNED_URL.toString()))
                // 核对响应头，保证重定向或禁止缓存等对外行为符合约定。
                .andExpect(header().string("Cache-Control", "no-store"));

        // 确认发生预期调用：按给定有效期生成私有对象 GET 签名地址。
        verify(urlSigner).signGet(
                // 使用 Duration 的 ofMinutes 处理当前参数，结果用于本段业务约束校验。
                "smart-mall-admin-test", "products/draft.png", Duration.ofMinutes(5));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 managedMediaHidesInvalidAndUnreferencedFiles：非法输入在触及后续业务副作用前被拒绝。
    void managedMediaHidesInvalidAndUnreferencedFiles() throws Exception {
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/files/not-an-id/content").with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isBadRequest())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = ?", MEDIA_ID);
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/files/" + FILE_ID + "/content")
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isNotFound())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(urlSigner);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 managedMediaFailsClosedWhenStorageIsUnavailable：依赖故障应返回稳定不可用错误且不伪造成功。
    void managedMediaFailsClosedWhenStorageIsUnavailable() throws Exception {
        // 模拟 按给定有效期生成私有对象 GET 签名地址。
        when(urlSigner.signGet(anyString(), anyString(), any(Duration.class)))
                // 设置上述模拟调用的返回值、失败或阶段回调，用于验证当前业务分支。
                .thenThrow(new ApiException(
                        // 指定本场景预期的稳定错误分类：依赖故障，返回固定消息避免暴露内部细节。
                        ErrorCode.DEPENDENCY_UNAVAILABLE,
                        "File storage is temporarily unavailable."));

        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/files/" + FILE_ID + "/content")
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isServiceUnavailable())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-009"));
    }

    // 插入本测试依赖的文件、商品及权限样本。
    private void insertFixtures() {
        // 按身份和预期状态条件更新 mall_category，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_ADMIN_FILE_CATEGORY', 'Admin file category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        // 按身份和预期状态条件更新 sys_user，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'admin_file_operator', '$2a$12$test-only-unused-hash',
                        'Admin file operator', 'ACTIVE')
                """, OPERATOR_ID);
        // 按身份和预期状态条件更新 sys_user_role、sys_role，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role(user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'PRODUCT_OPERATOR'
                """, OPERATOR_ID);
        // 按身份和预期状态条件更新 mall_product，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-ADMIN-FILE-PRODUCT', ?, 'Draft file product', 'DRAFT', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OPERATOR_ID, OPERATOR_ID);
        // 按身份和预期状态条件更新 sys_file_object，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-admin-test', 'products/draft.png', 'draft.png',
                        'image/png', 128, UNHEX(SHA2('admin-media-test', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, FILE_ID, OPERATOR_ID);
        // 按身份和预期状态条件更新 mall_product_media，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, 'IMAGE', 1, 0, 'Draft image')
                """, MEDIA_ID, PRODUCT_ID, FILE_ID);
    }

    // 删除本用例创建的测试记录以恢复初始状态。
    private void deleteTestData() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = ?", MEDIA_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
    }

    // 构造带指定权限声明的管理员测试身份。
    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        // 返回将标识转换为十进制文本。
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                // 设置测试身份的缓存权限声明，继续验证数据库实时授权是否优先。
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    // 把固定测试字节编码为 Base64 配置样本。
    private static String base64(String value) {
        // 返回Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8))（待校验值）。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
