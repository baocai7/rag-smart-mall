// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入测试请求身份或安全处理器 jwt。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 PATCH 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
// 引入 POST 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 响应头断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 引入 JSON 路径断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 HTTP 状态断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入固定测试 JWT 签名材料提供器。
import com.example.smartmall.test.JwtTestKeys;
// 引入明确 UTF-8 字节编码的常量。
import java.nio.charset.StandardCharsets;
// 引入编码固定测试配置值的工具。
import java.util.Base64;
// 引入 Hamcrest 匹配器 Matchers，辅助检查响应内容和集合。
import org.hamcrest.Matchers;
// 引入标记逐测试初始化方法的注解。
import org.junit.jupiter.api.BeforeEach;
// 引入标记测试方法的注解。
import org.junit.jupiter.api.Test;
// 引入从测试上下文注入依赖的注解。
import org.springframework.beans.factory.annotation.Autowired;
// 引入自动配置 HTTP 测试客户端的注解。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 引入加载 Spring Boot 测试上下文的注解。
import org.springframework.boot.test.context.SpringBootTest;
// 引入读写隔离测试数据库的工具。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 SimpleGrantedAuthority，支持本组测试的输入构造或结果核对。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 引入注册容器连接与测试配置的工具。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入标记动态测试配置方法的注解。
import org.springframework.test.context.DynamicPropertySource;
// 引入无需真实端口即可调用控制器的测试客户端。
import org.springframework.test.web.servlet.MockMvc;
// 引入隔离 MySQL 测试容器。
import org.testcontainers.containers.MySQLContainer;
// 引入声明受 Testcontainers 管理容器的注解。
import org.testcontainers.junit.jupiter.Container;
// 引入启用隔离容器生命周期的注解。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入指定容器镜像的类型。
import org.testcontainers.utility.DockerImageName;

// 加载实际 Spring Boot 应用上下文，验证控制器到数据库的完整调用。
@SpringBootTest
// 注入 MockMvc，在测试进程内执行 HTTP 请求与响应断言。
@AutoConfigureMockMvc
// 由 Testcontainers 管理本类测试容器的启动和释放。
@Testcontainers
// 验证后台商品创建及更新接口的业务行为、错误边界及返回数据。
class AdminProductWriteIT {

    // 保存CATEGORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long CATEGORY_ID = 9_770_001L;
    // 保存OTHER_CATEGORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OTHER_CATEGORY_ID = 9_770_002L;
    // 保存BRAND_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long BRAND_ID = 9_770_003L;
    // 保存OPERATOR_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OPERATOR_ID = 9_770_004L;
    // 保存EXISTING_PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long EXISTING_PRODUCT_ID = 9_770_010L;
    // 保存固定测试用个人信息加密配置，供本组用例复用。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 保存固定测试用个人信息 HMAC 配置，供本组用例复用。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    // 声明由测试框架管理的隔离容器实例。
    @Container
    // 创建本组独享的 MySQL 容器定义，避免访问开发数据库。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 固定测试容器镜像版本，保持数据库或缓存行为可重复。
            DockerImageName.parse("mysql:8.0.36"))
            // 为本组隔离测试指定独立数据库名称。
            .withDatabaseName("smart_mall_admin_product_write_it")
            // 设置隔离测试数据库账号。
            .withUsername("smart_mall_test")
            // 设置隔离容器专用的固定测试密码。
            .withPassword("smart_mall_test_password")
            // 允许测试数据库创建所需函数或触发器，供故障和迁移场景使用。
            .withCommand("--log-bin-trust-function-creators=1");

    // 注册在容器启动后取得的动态连接配置。
    @DynamicPropertySource
    // 将隔离测试容器的连接信息和本用例所需配置注入 Spring 测试上下文。
    static void registerProperties(DynamicPropertyRegistry registry) {
        // 将隔离 MySQL 容器的JDBC 地址提供给测试数据源。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 将隔离 MySQL 容器的测试用户名提供给测试数据源。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 将隔离 MySQL 容器的测试密码提供给测试数据源。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 配置测试 Redis 主机地址。
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        // 配置测试 Redis 端口，本组不依赖 Redis 服务。
        registry.add("spring.data.redis.port", () -> 1);
        // 注入固定测试用的 个人信息加密配置值，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 注入固定测试用的 个人信息 HMAC 配置值，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 注入固定测试用的 JWT 签名私钥，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 注入固定测试用的 JWT 验签公钥，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 注册测试前端源地址，满足安全配置初始化要求。
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        // 关闭本组未使用的 Redis 健康探测。
        registry.add("management.health.redis.enabled", () -> "false");
        // 关闭本组未使用的 Elasticsearch 健康探测。
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        // 关闭 Redis 仓储自动扫描，避免引入本组无关依赖。
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        // 关闭测试上下文的接口文档生成，缩小初始化范围。
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    // 从 Spring 测试上下文注入真实测试依赖。
    @Autowired
    // 保存Spring HTTP 测试客户端，供本组用例复用。
    private MockMvc mockMvc;

    // 从 Spring 测试上下文注入真实测试依赖。
    @Autowired
    // 保存隔离数据库 JDBC 访问入口，供本组用例复用。
    private JdbcTemplate jdbcTemplate;

    // 每个测试用例执行前调用初始化方法。
    @BeforeEach
    // 在每个测试前重建本组测试数据，避免其他用例的写入影响断言；此方法只由测试生命周期调用。
    void resetState() {
        // 仅按本组测试条件清除商品夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product WHERE product_no LIKE 'WRITE_%'");
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id IN (?, ?)",
                CATEGORY_ID, OTHER_CATEGORY_ID);
        // 仅按本组测试条件清除品牌夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_brand WHERE id = ?", BRAND_ID);
        // 仅按本组测试条件清除用户角色关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        // 仅按本组测试条件清除用户夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        // 向隔离测试数据库写入分类夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, sort_order, status)
                VALUES (?, NULL, 'WRITE_CATEGORY', 'Write category', 1, '/', 1, 'ENABLED'),
                       (?, NULL, 'WRITE_CATEGORY_TWO', 'Write category two', 1, '/', 2, 'DISABLED')
                """, CATEGORY_ID, OTHER_CATEGORY_ID);
        // 向隔离测试数据库写入品牌夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_brand
                  (id, brand_code, name, sort_order, status)
                VALUES (?, 'WRITE_BRAND', 'Write brand', 1, 'ENABLED')
                """, BRAND_ID);
        // 向隔离测试数据库写入用户夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'product_write_operator', '$2a$12$test-only-unused-hash',
                        'Product writer', 'ACTIVE')
                """, OPERATOR_ID);
        // 向隔离测试数据库写入用户角色关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, status, version,
                   created_by, updated_by)
                VALUES (?, 'WRITE_EXISTING', ?, ?, 'Existing title', 'DRAFT', 2, ?, ?)
                """, EXISTING_PRODUCT_ID, CATEGORY_ID, BRAND_ID, OPERATOR_ID, OPERATOR_ID);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证创建商品的权限边界，以及编号、文本和卖点规范化后以草稿状态保存。
    void createRequiresCatalogManageAndCreatesDraftWithNormalizedFields() throws Exception {
        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products")
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{}"))
                // 断言 HTTP 响应为 401，身份未认证。
                .andExpect(status().isUnauthorized());

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products")
                        // 为该请求附加指定的测试身份及权限。
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read")))
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"productNo\":\"WRITE_DENIED\",\"categoryId\":9770001,\"title\":\"Denied\"}"))
                // 断言 HTTP 响应为 403，当前身份没有访问权限。
                .andExpect(status().isForbidden());

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {
                                  "productNo":" write_new ",
                                  "categoryId":9770001,
                                  "brandId":9770003,
                                  "title":" New product ",
                                  "subtitle":" New subtitle ",
                                  "sellingPoints":[" Quiet "," Long battery "],
                                  "description":" Plain description ",
                                  "servicePolicy":" Seven day return "
                                }
                                """))
                // 断言 HTTP 响应为 201，资源创建成功。
                .andExpect(status().isCreated())
                // 核对 Location 响应头指向新创建的资源地址。
                .andExpect(header().string("Location", Matchers.matchesPattern(
                        ".*/api/v1/admin/products/[0-9]+")))
                // 核对商品编号为 "WRITE_NEW"。
                .andExpect(jsonPath("$.data.productNo").value("WRITE_NEW"))
                // 核对标题为 "New product"。
                .andExpect(jsonPath("$.data.title").value("New product"))
                // 核对状态为 "DRAFT"。
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                // 核对MySQL 数据版本为 0。
                .andExpect(jsonPath("$.data.mysqlVersion").value(0))
                // 核对sellingPoints[0]为 "Quiet"。
                .andExpect(jsonPath("$.data.sellingPoints[0]").value("Quiet"))
                // 核对描述为 "Plain description"。
                .andExpect(jsonPath("$.data.description").value("Plain description"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证重复商品编号返回冲突，含 HTML 的纯文本描述返回参数错误。
    void duplicateNumberAndHtmlDescriptionAreRejected() throws Exception {
        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"productNo":"WRITE_EXISTING","categoryId":9770001,
                                 "title":"Duplicate"}
                                """))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/products")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"productNo":"WRITE_HTML","categoryId":9770001,
                                 "title":"Unsafe","description":"<script>alert(1)</script>"}
                                """))
                // 断言 HTTP 响应为 400，请求参数无效。
                .andExpect(status().isBadRequest())
                // 核对统一响应码为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证更新通过预期版本进行条件写入，版本冲突时不覆盖已保存数据。
    void updateUsesVersionCasAndPreservesDataOnConflict() throws Exception {
        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/products/" + EXISTING_PRODUCT_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"title":" Updated title ","description":null,"version":2}
                                """))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对标题为 "Updated title"。
                .andExpect(jsonPath("$.data.title").value("Updated title"))
                // 核对描述为 ""。
                .andExpect(jsonPath("$.data.description").value(""))
                // 核对MySQL 数据版本为 3。
                .andExpect(jsonPath("$.data.mysqlVersion").value(3));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/products/" + EXISTING_PRODUCT_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"title\":\"Stale\",\"version\":2}"))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证更新商品不能引用不存在分类，也不能修改已经软删除的商品。
    void updateRejectsMissingCategoryAndSoftDeletedProduct() throws Exception {
        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/products/" + EXISTING_PRODUCT_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"categoryId\":999999999,\"version\":2}"))
                // 断言 HTTP 响应为 404，资源不存在或不可见。
                .andExpect(status().isNotFound())
                // 核对统一响应码为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 修改商品的软删除标记，模拟删除或恢复后的可见性。
        jdbcTemplate.update("UPDATE mall_product SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = ?",
                EXISTING_PRODUCT_ID);
        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/products/" + EXISTING_PRODUCT_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType("application/json")
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"title\":\"Deleted\",\"version\":2}"))
                // 断言 HTTP 响应为 404，资源不存在或不可见。
                .andExpect(status().isNotFound())
                // 核对统一响应码为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    // 生成带操作人身份和 catalog:manage 权限的测试 JWT 请求处理器。
    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor manager() {
        // 返回可附加到请求上的测试 JWT 身份。
        return jwt()
                // 将 JWT 主体设为测试操作人 ID，供服务读取当前用户身份。
                .jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                // 为测试请求声明 catalog:manage 权限，使请求进入实际业务授权检查。
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    // 将固定测试字符串按 UTF-8 编码后转成 Base64，满足测试配置的密钥格式要求。
    private static String base64(String value) {
        // 返回固定输入的 UTF-8 Base64 编码，用于测试配置。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
