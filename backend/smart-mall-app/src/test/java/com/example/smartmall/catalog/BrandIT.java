// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 Hamcrest 匹配器 hasItem，辅助检查响应内容和集合。
import static org.hamcrest.Matchers.hasItem;
// 引入 Hamcrest 匹配器 not，辅助检查响应内容和集合。
import static org.hamcrest.Matchers.not;
// 引入 AssertJ assertThat 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThat;
// 引入测试请求身份或安全处理器 jwt。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 GET 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 DELETE 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
// 引入 PATCH 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
// 引入 POST 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
// 引入 MediaType，支持本组测试的输入构造或结果核对。
import org.springframework.http.MediaType;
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
// 验证品牌公开查询与后台写入接口的业务行为、错误边界及返回数据。
class BrandIT {

    // 保存BRAND_A_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long BRAND_A_ID = 9_600_001L;
    // 保存BRAND_B_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long BRAND_B_ID = 9_600_002L;
    // 保存DELETED_BRAND_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long DELETED_BRAND_ID = 9_600_003L;
    // 保存OPERATOR_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OPERATOR_ID = 9_600_101L;
    // 保存PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long PRODUCT_ID = 9_600_102L;
    // 保存PRODUCT_B_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long PRODUCT_B_ID = 9_600_103L;
    // 保存CATEGORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long CATEGORY_ID = 2_000_000_000_000_001L;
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
            .withDatabaseName("smart_mall_brand_it")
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
        // 按表之间的引用顺序清除本组测试夹具，供测试重建数据使用。
        deleteTestData();
        // 向隔离测试数据库写入分类夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, sort_order, status, deleted_at)
                VALUES (?, NULL, 'TEST_BRAND_CATEGORY', 'Brand test category',
                        1, '/', 0, 'ENABLED', NULL)
                """, CATEGORY_ID);
        // 向隔离测试数据库写入品牌夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_brand
                  (id, brand_code, name, description, sort_order, status, version, deleted_at)
                VALUES
                  (?, 'TEST_BRAND_B', 'Beta brand', NULL, 20, 'DISABLED', 2, NULL),
                  (?, 'TEST_BRAND_A', 'Alpha brand', 'Alpha description', 10, 'ENABLED', 1, NULL),
                  (?, 'TEST_BRAND_DELETED', 'Deleted brand', NULL, 1, 'ENABLED', 0,
                   CURRENT_TIMESTAMP(3))
                """, BRAND_B_ID, BRAND_A_ID, DELETED_BRAND_ID);
        // 向隔离测试数据库写入用户夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'brand_operator_test', '$2a$12$test-only-unused-hash',
                        'Brand operator', 'ACTIVE')
                """, OPERATOR_ID);
        // 向隔离测试数据库写入用户角色关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-BRAND-PRODUCT', ?, ?, 'Brand count product', 'DRAFT', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, BRAND_A_ID, OPERATOR_ID, OPERATOR_ID);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证品牌后台的查询与修改均要求当前目录管理权限。
    void adminBrandListRequiresCatalogManage() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/brands"))
                // 断言 HTTP 响应为 401，身份未认证。
                .andExpect(status().isUnauthorized())
                // 核对统一响应码为 "ERR-004"。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/brands")
                        // 为该请求附加指定的测试身份及权限。
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read"))))
                // 断言 HTTP 响应为 403，当前身份没有访问权限。
                .andExpect(status().isForbidden())
                // 核对统一响应码为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/brands")
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"code":"TEST_DENIED","name":"Denied"}
                                """))
                // 断言 HTTP 响应为 401，身份未认证。
                .andExpect(status().isUnauthorized())
                // 核对统一响应码为 "ERR-004"。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read")))
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"name":"Denied","version":1}
                                """))
                // 断言 HTTP 响应为 403，当前身份没有访问权限。
                .andExpect(status().isForbidden())
                // 核对统一响应码为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/brands/" + BRAND_B_ID)
                        // 设置乐观锁版本查询参数，构造筛选、分页或乐观锁输入。
                        .param("version", "2")
                        // 为该请求附加指定的测试身份及权限。
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read"))))
                // 断言 HTTP 响应为 403，当前身份没有访问权限。
                .andExpect(status().isForbidden())
                // 核对统一响应码为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证公开品牌只包含启用且确有在售商品的品牌，并保持固定排序。
    void publicBrandListReturnsOnlyEnabledBrandsWithOnSaleProducts() throws Exception {
        // 将测试商品的启用或业务状态设为 'ON_SALE'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE mall_product SET status = 'ON_SALE' WHERE id = ?", PRODUCT_ID);
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-BRAND-PRODUCT-B', ?, ?, 'Second brand product',
                        'ON_SALE', ?, ?)
                """, PRODUCT_B_ID, CATEGORY_ID, BRAND_B_ID, OPERATOR_ID, OPERATOR_ID);

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/brands"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对length()为 1。
                .andExpect(jsonPath("$.data.length()").value(1))
                // 核对数据[0]为 "Alpha brand"。
                .andExpect(jsonPath("$.data[0]").value("Alpha brand"));

        // 将测试品牌的启用或业务状态设为 'ENABLED'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE mall_brand SET status = 'ENABLED' WHERE id = ?", BRAND_B_ID);
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/brands"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对length()为 2。
                .andExpect(jsonPath("$.data.length()").value(2))
                // 核对数据[0]为 "Alpha brand"。
                .andExpect(jsonPath("$.data[0]").value("Alpha brand"))
                // 核对数据[1]为 "Beta brand"。
                .andExpect(jsonPath("$.data[1]").value("Beta brand"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证没有在售商品时公开品牌接口返回空数组。
    void publicBrandListReturnsEmptyWhenNoProductIsOnSale() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/brands"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对length()为 0。
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证品牌后台列表按固定顺序返回描述、启停状态、商品数和版本，并过滤软删除记录。
    void adminBrandListReturnsManagementFieldsInStableOrder() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/brands")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对length()为 2。
                .andExpect(jsonPath("$.data.length()").value(2))
                // 核对数据[0].id（ID）为 Long.toString(BRAND_A_ID。
                .andExpect(jsonPath("$.data[0].id").value(Long.toString(BRAND_A_ID)))
                // 核对数据[0].code（编码）为 "TEST_BRAND_A"。
                .andExpect(jsonPath("$.data[0].code").value("TEST_BRAND_A"))
                // 核对数据[0].description（描述）为 "Alpha description"。
                .andExpect(jsonPath("$.data[0].description").value("Alpha description"))
                // 核对数据[0].enabled（启用标记）为 true。
                .andExpect(jsonPath("$.data[0].enabled").value(true))
                // 核对数据[0].productCount（关联商品数）为 1。
                .andExpect(jsonPath("$.data[0].productCount").value(1))
                // 核对数据[0].version（乐观锁版本）为 1。
                .andExpect(jsonPath("$.data[0].version").value(1))
                // 核对数据[1].code（编码）为 "TEST_BRAND_B"。
                .andExpect(jsonPath("$.data[1].code").value("TEST_BRAND_B"))
                // 核对数据[1].enabled（启用标记）为 false。
                .andExpect(jsonPath("$.data[1].enabled").value(false))
                // 选择响应中的数据[*].code（编码），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data[*].code", not(hasItem("TEST_BRAND_DELETED"))));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证创建品牌会规范化输入，默认停用且初始版本和关联商品数为零。
    void createsDisabledBrandWithNormalizedFields() throws Exception {
        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/brands")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {
                                  "code":" test_brand_created ",
                                  "name":" Created brand ",
                                  "description":" Created description ",
                                  "sort":30
                                }
                                """))
                // 断言 HTTP 响应为 201，资源创建成功。
                .andExpect(status().isCreated())
                // 确认ID按字符串输出，避免前端大整数精度丢失。
                .andExpect(jsonPath("$.data.id").isString())
                // 核对编码为 "TEST_BRAND_CREATED"。
                .andExpect(jsonPath("$.data.code").value("TEST_BRAND_CREATED"))
                // 核对名称为 "Created brand"。
                .andExpect(jsonPath("$.data.name").value("Created brand"))
                // 核对描述为 "Created description"。
                .andExpect(jsonPath("$.data.description").value("Created description"))
                // 核对排序值为 30。
                .andExpect(jsonPath("$.data.sort").value(30))
                // 核对启用标记为 false。
                .andExpect(jsonPath("$.data.enabled").value(false))
                // 核对关联商品数为 0。
                .andExpect(jsonPath("$.data.productCount").value(0))
                // 核对乐观锁版本为 0。
                .andExpect(jsonPath("$.data.version").value(0));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证软删除品牌的编码仍受唯一约束保护，不能重新占用。
    void deletedBrandCodeRemainsReserved() throws Exception {
        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/brands")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"code":"test_brand_deleted","name":"Replacement"}
                                """))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证品牌可变字段的更新与显式清空描述，并使用乐观锁拒绝过期版本。
    void updatesMutableFieldsAndClearsDescriptionWithOptimisticLock() throws Exception {
        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {
                                  "name":" Updated brand ",
                                  "description":null,
                                  "sort":7,
                                  "version":1
                                }
                                """))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对编码为 "TEST_BRAND_A"。
                .andExpect(jsonPath("$.data.code").value("TEST_BRAND_A"))
                // 核对名称为 "Updated brand"。
                .andExpect(jsonPath("$.data.name").value("Updated brand"))
                // 核对排序值为 7。
                .andExpect(jsonPath("$.data.sort").value(7))
                // 核对乐观锁版本为 2。
                .andExpect(jsonPath("$.data.version").value(2));

        // 执行测试 SQL，构造本用例的数据库状态。
        String description = jdbcTemplate.queryForObject(
                "SELECT description FROM mall_brand WHERE id = ?", String.class, BRAND_A_ID);
        // 断言数据库描述为空值。
        assertThat(description).isNull();

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"name":"Stale update","version":1}
                                """))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证品牌更新中非法字段及缺失版本等输入被拒绝。
    void rejectsInvalidUpdateRequests() throws Exception {
        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/brands/not-an-id")
                        // 为该请求附加指定的测试身份及权限。
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage")))
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"name":"Updated","version":1}
                                """))
                // 断言 HTTP 响应为 400，请求参数无效。
                .andExpect(status().isBadRequest())
                // 核对统一响应码为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"version":1}
                                """))
                // 断言 HTTP 响应为 400，请求参数无效。
                .andExpect(status().isBadRequest())
                // 核对统一响应码为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"name":"Missing version"}
                                """))
                // 断言 HTTP 响应为 400，请求参数无效。
                .andExpect(status().isBadRequest())
                // 核对统一响应码为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证品牌有在售商品时不能停用，允许的启停变更按乐观锁递增版本。
    void statusChangeBlocksOnSaleProductsAndUsesOptimisticLock() throws Exception {
        // 将测试商品的启用或业务状态设为 'ON_SALE'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE mall_product SET status = 'ON_SALE' WHERE id = ?", PRODUCT_ID);

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID + "/status")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"enabled":false,"version":1}
                                """))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 将测试商品的启用或业务状态设为 'OFF_SALE'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE mall_product SET status = 'OFF_SALE' WHERE id = ?", PRODUCT_ID);
        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_A_ID + "/status")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"enabled":false,"version":1}
                                """))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对启用标记为 false。
                .andExpect(jsonPath("$.data.enabled").value(false))
                // 核对乐观锁版本为 2。
                .andExpect(jsonPath("$.data.version").value(2));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/brands/" + BRAND_B_ID + "/status")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"enabled":true,"version":2}
                                """))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对启用标记为 true。
                .andExpect(jsonPath("$.data.enabled").value(true))
                // 核对乐观锁版本为 3。
                .andExpect(jsonPath("$.data.version").value(3));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证删除品牌要求已经停用、没有商品引用且请求版本为当前版本。
    void deleteRequiresDisabledUnreferencedBrandAndCurrentVersion() throws Exception {
        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/brands/" + BRAND_A_ID)
                        // 设置乐观锁版本查询参数，构造筛选、分页或乐观锁输入。
                        .param("version", "1")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager()))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 将测试品牌的启用或业务状态设为 'DISABLED'，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE mall_brand SET status = 'DISABLED' WHERE id = ?", BRAND_A_ID);
        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/brands/" + BRAND_A_ID)
                        // 设置乐观锁版本查询参数，构造筛选、分页或乐观锁输入。
                        .param("version", "1")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager()))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/brands/" + BRAND_B_ID)
                        // 设置乐观锁版本查询参数，构造筛选、分页或乐观锁输入。
                        .param("version", "1")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager()))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/brands/" + BRAND_B_ID)
                        // 设置乐观锁版本查询参数，构造筛选、分页或乐观锁输入。
                        .param("version", "2")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager()))
                // 断言 HTTP 响应为 204，删除成功且无响应数据。
                .andExpect(status().isNoContent());

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/brands")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 选择响应中的数据[*].code（编码），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data[*].code", not(hasItem("TEST_BRAND_B"))));
    }

    // 按表之间的引用顺序清除本组测试夹具，供测试重建数据使用。
    private void deleteTestData() {
        // 仅按本组测试条件清除商品夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id IN (?, ?)", PRODUCT_ID, PRODUCT_B_ID);
        // 仅按本组测试条件清除用户角色关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        // 仅按本组测试条件清除用户夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
        // 仅按本组测试条件清除品牌夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_brand WHERE brand_code LIKE 'TEST\\_BRAND\\_%'");
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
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
