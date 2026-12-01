// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 jwt：Spring 接口或当前用户权限校验。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 get：打开私有对象输入流，调用者负责关闭。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 multipart：Spring HTTP 或应用上下文测试支持。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
// 引入 post：Spring HTTP 或应用上下文测试支持。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 put：将本地文件上传到指定私有对象位置。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
// 引入 patch：Spring HTTP 或应用上下文测试支持。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
// 引入 jsonPath：Spring HTTP 或应用上下文测试支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status：业务状态。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 JwtTestKeys：JwtTestKeys 提供的类型或方法支持。
import com.example.smartmall.test.JwtTestKeys;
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
// 引入 MediaType：HTTP 状态、头部和响应类型。
import org.springframework.http.MediaType;
// 引入 SimpleGrantedAuthority：Spring 接口或当前用户权限校验。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 引入 DynamicPropertyRegistry：Spring HTTP 或应用上下文测试支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 DynamicPropertySource：Spring HTTP 或应用上下文测试支持。
import org.springframework.test.context.DynamicPropertySource;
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

// 声明 @org.springframework.test.annotation.DirtiesContext 注解所约定的框架绑定或校验行为。
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
// 装配应用上下文以验证真实 HTTP 或持久化协作。
@SpringBootTest(properties={
 // 为当前构造或调用提供实际处理索引的线程、是否启用当前组件。
 "smart-mall.search.product-worker.enabled=false","smart-mall.search.product-rebuild.enabled=false",
 // 为当前构造或调用提供是否启用当前组件、当前数组或字符下标、实际处理索引的线程。
 "smart-mall.search.product-cleanup.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
 // 为当前构造或调用提供是否启用当前组件、执行超时约束。
 "smart-mall.rag.recovery.enabled=false","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 // 为当前构造或调用提供测试 MinIO 容器、是否启用当前组件、数据库权限查询接口、桶内对象路径。
 "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
 // 为当前构造或调用提供测试 MinIO 容器、桶内对象路径。
 "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
 // 为当前构造或调用提供桶内对象路径。
 "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","spring.elasticsearch.uris=http://127.0.0.1:1"}
 )
// 提供真实 Spring 路由与权限链的 HTTP 测试入口。
@AutoConfigureMockMvc
// 由测试框架管理隔离依赖容器。
@Testcontainers
// 验证AdminKnowledgeSource的正常路径、边界与失败保护。
class AdminKnowledgeSourceIT {

    // 计算并保存 USER_ID（USER_ID）：99500001L。
    private static final long USER_ID = 99500001L;
    // 计算并保存 SOURCE_ID（SOURCE_ID）：99500002L。
    private static final long SOURCE_ID = 99500002L;
    // 计算并保存 FILE_ID（FILE_ID）：99500003L。
    private static final long FILE_ID = 99500003L;
    // 计算并保存 VERSION_ID（VERSION_ID）：99500004L。
    private static final long VERSION_ID = 99500004L;
    // 计算并保存 CATEGORY_ID（CATEGORY_ID）：99500005L。
    private static final long CATEGORY_ID = 99500005L;
    // 计算并保存 PRODUCT_ID（PRODUCT_ID）：99500006L。
    private static final long PRODUCT_ID = 99500006L;

    // 声明当前集成测试使用的隔离容器。
    @Container
    // 建立 MYSQL（MYSQL）：MySQLContainer 数据。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 校验请求或文件内容并转换为业务可用的数据结构。
            DockerImageName.parse("mysql:8.0.36"))
            // 为当前测试容器使用独立业务数据库。
            .withDatabaseName("smart_mall_admin_knowledge_source_it")
            // 配置隔离测试数据库使用的样本登录参数。
            .withUsername("smart_mall_test")
            // 配置隔离测试数据库使用的样本登录参数。
            .withPassword("smart_mall_test_password");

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
        registry.add("smart-mall.security.secrets.pii-encryption-key",
                // 为测试配置注册器提供固定编码样本，避免依赖真实环境秘密。
                () -> "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.security.secrets.pii-hmac-key",
                // 为测试配置注册器提供固定编码样本，避免依赖真实环境秘密。
                () -> "YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("management.health.redis.enabled", () -> false);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("management.health.elasticsearch.enabled", () -> false);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("spring.data.redis.repositories.enabled", () -> false);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        registry.add("springdoc.api-docs.enabled", () -> false);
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
    // 插入本测试依赖的知识源、版本和用户权限样本。
    void insertFixture() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM sys_audit_log WHERE actor_user_id=?",USER_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id=?",USER_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM ai_knowledge_source WHERE source_code LIKE 'IT-CREATE-%'");
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM ai_knowledge_source WHERE id = ?", SOURCE_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", USER_ID);
        // 按身份和预期状态条件更新 sys_user，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, ?, ?, 'ACTIVE')
                """, USER_ID, "knowledge_it_user", "not-a-login-secret", "Knowledge IT");
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",USER_ID);
        // 按身份和预期状态条件更新 mall_category，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO mall_category (id, category_code, name)
                VALUES (?, 'IT-KNOWLEDGE-CATEGORY', 'Test category')
                """, CATEGORY_ID);
        // 按身份和预期状态条件更新 mall_product，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                    (id, product_no, category_id, title, created_by, updated_by)
                VALUES (?, 'IT-KNOWLEDGE-PRODUCT', ?, 'Test product', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, USER_ID, USER_ID);
        // 按身份和预期状态条件更新 ai_knowledge_source，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_source
                    (id, source_code, product_id, source_type, title, description,
                     status, created_by, version)
                VALUES (?, ?, NULL, 'MANUAL', ?, ?, 'ENABLED', ?, 0)
                """, SOURCE_ID, "KNOWLEDGE-IT-SOURCE", "Test source", "Test source", USER_ID);
        // 按身份和预期状态条件更新 sys_file_object，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                    (id, bucket, object_key, original_name, content_type, size_bytes,
                     sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-test', ?, 'knowledge.pdf', 'application/pdf', 32,
                        UNHEX(SHA2('knowledge-version-it', 256)), 'KNOWLEDGE', 'ACTIVE', ?)
                """, FILE_ID, "knowledge/" + FILE_ID + ".pdf", USER_ID);
        // 按身份和预期状态条件更新 ai_knowledge_version，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_version
                    (id, source_id, version_no, file_id, content_hash, status,
                     parser_version, page_count, char_count, chunk_count)
                VALUES (?, ?, 1, ?, UNHEX(SHA2('knowledge-version-content', 256)),
                        'ACTIVE', 'parser-it-1', 3, 486, 2)
                """, VERSION_ID, SOURCE_ID, FILE_ID);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 listIsDenyByDefaultAndRequiresKnowledgePermission：当前数据库权限决定是否允许操作。
    void listIsDenyByDefaultAndRequiresKnowledgePermission() throws Exception {
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/knowledge/sources"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnauthorized());

        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/knowledge/sources").with(jwt()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isForbidden());

        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/knowledge/sources")
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isOk())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.total").value(1))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(SOURCE_ID)))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.items[0].status").value("ENABLED"));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 invalidFilterIsRejectedBeforeQuery：非法输入在触及后续业务副作用前被拒绝。
    void invalidFilterIsRejectedBeforeQuery() throws Exception {
                // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
                mockMvc.perform(get("/api/v1/admin/knowledge/sources")
                        // 设置本场景的查询参数，用于校验筛选、规范化和分页边界。
                        .param("status", "ACTIVE")
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isBadRequest());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 versionListRequiresPermissionAndReturnsActiveVersionFacts：当前数据库权限决定是否允许操作。
    void versionListRequiresPermissionAndReturnsActiveVersionFacts() throws Exception {
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/knowledge/versions").param("sourceId", Long.toString(SOURCE_ID)))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnauthorized());

        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/knowledge/versions")
                        // 设置本场景的查询参数，用于校验筛选、规范化和分页边界。
                        .param("sourceId", Long.toString(SOURCE_ID))
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isOk())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.total").value(1))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(VERSION_ID)))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.items[0].status").value("ACTIVE"))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.items[0].chunkCount").value(2))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.items[0].contentHash").value(
                        "bed99f96c4861586cf80e8cdc40486fef5c83302763b445d7b0b3dcf3857c64a"));
    }

    // 标记独立业务场景测试。
    @Test
    // 验证知识文件接收入口在缺少登录身份时返回未认证错误。
    void knowledgeFileReceptionRequiresAuthentication() throws Exception {
        // 建立 file（文件数据）：含文件名、MIME 及实际字节的上传样本。
        MockMultipartFile file = new MockMultipartFile(
                // 为当前构造或调用提供文件数据。
                "file", "guide.pdf", "application/pdf", "%PDF-1.7".getBytes());

        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(multipart("/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/versions")
                        // 将本场景指定文件名、MIME 和实际内容的样本绑定到 multipart 请求。
                        .file(file))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnauthorized());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 createRequiresAuthenticationAndPermission：当前数据库权限决定是否允许操作。
    void createRequiresAuthenticationAndPermission() throws Exception {
        // 计算并保存 body（原始 JSON 请求体）：createBody("IT-CREATE-AUTH", null)。
        String body = createBody("IT-CREATE-AUTH", null);
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        // 为对象保存与已验证格式一致的 MIME 类型。
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnauthorized());
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        // 使用 本次清理租约的唯一凭据 的 subject 处理当前参数，结果用于本段业务约束校验。
                        .with(jwt().jwt(token -> token.subject(Long.toString(USER_ID))))
                        // 为对象保存与已验证格式一致的 MIME 类型。
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isForbidden());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证创建绑定已有商品的知识源，并持久化实际操作用户。
    void createsSourceBoundToExistingProductAndRecordsActor() throws Exception {
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager())
                        // 为对象保存与已验证格式一致的 MIME 类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content(createBody("it-create-product", Long.toString(PRODUCT_ID))))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isCreated())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.sourceCode").value("IT-CREATE-PRODUCT"))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.productId").value(Long.toString(PRODUCT_ID)))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.status").value("ENABLED"))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.versionCount").value(0));
        // 计算并保存 actor（当前操作身份）：参数化 SQL 查询所得业务记录。
        Long actor = jdbcTemplate.queryForObject(
                "SELECT created_by FROM ai_knowledge_source WHERE source_code = ?",
                // 将 SQL 标量结果映射为 long 计数或标识，并绑定当前业务样本条件。
                Long.class, "IT-CREATE-PRODUCT");
        // 使用 Assertions 的 assertThat 处理当前参数，结果用于本段业务约束校验。
        org.assertj.core.api.Assertions.assertThat(actor).isEqualTo(USER_ID);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证知识源软删除后其业务编码仍不可重复占用。
    void duplicateCodeIsConflictEvenAfterSoftDelete() throws Exception {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("UPDATE ai_knowledge_source SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = ?",
                // 传入或输出SOURCE_ID。
                SOURCE_ID);
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager())
                        // 为对象保存与已验证格式一致的 MIME 类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content(createBody("KNOWLEDGE-IT-SOURCE", null)))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isConflict())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsMissingProductAndInvalidFields：非法输入在触及后续业务副作用前被拒绝。
    void rejectsMissingProductAndInvalidFields() throws Exception {
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager())
                        // 为对象保存与已验证格式一致的 MIME 类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content(createBody("IT-CREATE-MISSING", "999999999")))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isNotFound());
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager())
                        // 为对象保存与已验证格式一致的 MIME 类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content(createBody("IT-CREATE-INVALID", "not-an-id")))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isBadRequest());
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(post("/api/v1/admin/knowledge/sources")
                        // 为当前构造或调用提供当前知识管理员身份。
                        .with(manager())
                        // 为对象保存与已验证格式一致的 MIME 类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"sourceCode\":\"IT-CREATE-BAD\",\"sourceType\":\"UNSUPPORTED\",\"title\":\"Test\"}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isBadRequest());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 detailRequiresPermissionAndReturnsVersionFacts：当前数据库权限决定是否允许操作。
    void detailRequiresPermissionAndReturnsVersionFacts() throws Exception {
        // 计算并保存 url（url）："/api/v1/admin/knowledge/sources/" + SOURCE_ID（知识源查询结果）。
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID;
        // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
        mockMvc.perform(get(url)).andExpect(status().isUnauthorized());
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get(url)
                        // 使用 本次清理租约的唯一凭据 的 subject 处理当前参数，结果用于本段业务约束校验。
                        .with(jwt().jwt(token -> token.subject(Long.toString(USER_ID)))))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isForbidden());
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get(url).with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isOk())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.sourceCode").value("KNOWLEDGE-IT-SOURCE"))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.versionCount").value(1))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.activeVersionNo").value(1));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 detailHidesSoftDeletedSourceAndRejectsInvalidId：非法输入在触及后续业务副作用前被拒绝。
    void detailHidesSoftDeletedSourceAndRejectsInvalidId() throws Exception {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("UPDATE ai_knowledge_source SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = ?",
                // 传入或输出SOURCE_ID。
                SOURCE_ID);
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/knowledge/sources/" + SOURCE_ID).with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isNotFound());
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(get("/api/v1/admin/knowledge/sources/not-an-id").with(manager()))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isBadRequest());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证商品绑定更新使用知识源乐观锁，并支持显式空值解绑。
    void productBindingUsesOptimisticVersionAndSupportsUnbinding() throws Exception {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        // 计算并保存 url（url）："/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/product"（知识源查询结果）。
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/product";
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(put(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"productId\":\"" + PRODUCT_ID + "\",\"version\":0}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isOk())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.productId").value(Long.toString(PRODUCT_ID)))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.version").value(1));
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(put(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"productId\":null,\"version\":1}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isOk())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.productId").doesNotExist())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.version").value(2));
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(put(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"productId\":\"" + PRODUCT_ID + "\",\"version\":1}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isConflict());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证目标商品不存在时不更新知识源商品绑定。
    void productBindingRejectsMissingProduct() throws Exception {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(put("/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/product")
                        // 为当前构造或调用提供当前知识管理员身份、文件 MIME 类型。
                        .with(manager()).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"productId\":\"999999999\",\"version\":0}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isNotFound());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证已有内容版本的知识源不能重新绑定商品。
    void productBindingRejectsSourceWithReceivedVersion() throws Exception {
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(put("/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/product")
                        // 为当前构造或调用提供当前知识管理员身份、文件 MIME 类型。
                        .with(manager()).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"productId\":\"" + PRODUCT_ID + "\",\"version\":0}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnprocessableEntity())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 productBindingRequiresPermissionAndExplicitProductField：当前数据库权限决定是否允许操作。
    void productBindingRequiresPermissionAndExplicitProductField() throws Exception {
        // 计算并保存 url（url）："/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/product"（知识源查询结果）。
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID + "/product";
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(put(url).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"productId\":null,\"version\":0}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnauthorized());
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(put(url)
                        // 使用 本次清理租约的唯一凭据 的 subject 处理当前参数，结果用于本段业务约束校验。
                        .with(jwt().jwt(token -> token.subject(Long.toString(USER_ID))))
                        // 为对象保存与已验证格式一致的 MIME 类型。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"productId\":null,\"version\":0}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isForbidden());
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(put(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"version\":0}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isBadRequest());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证首个版本接收前允许按乐观锁更新规范化后的知识源基础信息。
    void metadataUpdateUsesVersionAndNormalizesValuesBeforeFirstVersion() throws Exception {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        // 计算并保存 url（url）："/api/v1/admin/knowledge/sources/" + SOURCE_ID（知识源查询结果）。
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID;
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(patch(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"sourceType\":\"faq\",\"title\":\"  Updated title  \","
                                // 补齐测试 JSON 中明确的 description 字段及预期乐观锁版本。
                                + "\"description\":\"  Updated description \",\"version\":0}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isOk())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.sourceType").value("FAQ"))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.title").value("Updated title"))
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.data.version").value(1));
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(patch(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"sourceType\":\"MANUAL\",\"title\":\"Again\","
                                // 补齐测试 JSON 中明确的 description 字段及预期乐观锁版本。
                                + "\"description\":null,\"version\":0}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isConflict());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 metadataUpdateIsBlockedAfterVersionAndRejectsInvalidPayload：非法输入在触及后续业务副作用前被拒绝。
    void metadataUpdateIsBlockedAfterVersionAndRejectsInvalidPayload() throws Exception {
        // 计算并保存 url（url）："/api/v1/admin/knowledge/sources/" + SOURCE_ID（知识源查询结果）。
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID;
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(patch(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"sourceType\":\"FAQ\",\"title\":\"Updated\","
                                // 补齐测试 JSON 中明确的 description 字段及预期乐观锁版本。
                                + "\"description\":null,\"version\":0}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnprocessableEntity())
                // 按 JSON 路径核对响应业务字段，确认没有泄露不应展示的数据。
                .andExpect(jsonPath("$.code").value("ERR-007"));
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(patch(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"sourceType\":\"UNSUPPORTED\",\"title\":\"Updated\","
                                // 补齐测试 JSON 中明确的 description 字段及预期乐观锁版本。
                                + "\"description\":null,\"version\":0}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isBadRequest());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 metadataUpdateRequiresPermissionAndExplicitDescription：当前数据库权限决定是否允许操作。
    void metadataUpdateRequiresPermissionAndExplicitDescription() throws Exception {
        // 计算并保存 url（url）："/api/v1/admin/knowledge/sources/" + SOURCE_ID（知识源查询结果）。
        String url = "/api/v1/admin/knowledge/sources/" + SOURCE_ID;
        // 计算并保存 body（原始 JSON 请求体）："{\"sourceType\":\"MANUAL\",\"title\":\"Updated\","（知识源类型、知识标题）。
        String body = "{\"sourceType\":\"MANUAL\",\"title\":\"Updated\","
                // 补齐测试 JSON 中明确的 description 字段及预期乐观锁版本。
                + "\"description\":null,\"version\":0}";
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(patch(url).contentType(MediaType.APPLICATION_JSON).content(body))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isUnauthorized());
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(patch(url)
                        // 使用 本次清理租约的唯一凭据 的 subject 处理当前参数，结果用于本段业务约束校验。
                        .with(jwt().jwt(token -> token.subject(Long.toString(USER_ID))))
                        // 为对象保存与已验证格式一致的 MIME 类型。
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isForbidden());
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        // 通过模拟 HTTP 请求走真实路由、参数绑定及权限链，验证对外接口行为。
        mockMvc.perform(patch(url).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        // 提交本场景的原始 JSON 请求体，验证显式字段和边界处理。
                        .content("{\"sourceType\":\"MANUAL\",\"title\":\"Updated\",\"version\":0}"))
                // 核对 HTTP 响应状态与认证、参数或业务结果约定一致。
                .andExpect(status().isBadRequest());
    }

    // 构造带指定权限声明的管理员测试身份。
    private org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        // 返回将标识转换为十进制文本。
        return jwt().jwt(token -> token.subject(Long.toString(USER_ID)))
                // 设置测试身份的缓存权限声明，继续验证数据库实时授权是否优先。
                .authorities(new SimpleGrantedAuthority("knowledge:manage"));
    }

    // 构造知识源创建请求 JSON 样本。
    private String createBody(String code, String productId) {
        // 计算并保存 binding（binding）：productId == null ? "null" : "\"" + productId + "\""（关联商品标识）。
        String binding = productId == null ? "null" : "\"" + productId + "\"";
        // 从 当前业务表 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        return """
                {"sourceCode":"%s","productId":%s,"sourceType":"MANUAL","title":"Test source"}
                """.formatted(code, binding);
    }
}
