// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 Hamcrest 匹配器 containsString，辅助检查响应内容和集合。
import static org.hamcrest.Matchers.containsString;
// 引入 Hamcrest 匹配器 not，辅助检查响应内容和集合。
import static org.hamcrest.Matchers.not;
// 引入测试请求身份或安全处理器 jwt。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 GET 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 响应体断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
// 验证后台商品分页列表接口的业务行为、错误边界及返回数据。
class AdminProductListIT {

    // 保存ROOT_CATEGORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long ROOT_CATEGORY_ID = 9_750_001L;
    // 保存CHILD_CATEGORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long CHILD_CATEGORY_ID = 9_750_002L;
    // 保存OTHER_CATEGORY_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OTHER_CATEGORY_ID = 9_750_003L;
    // 保存BRAND_A_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long BRAND_A_ID = 9_750_004L;
    // 保存BRAND_B_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long BRAND_B_ID = 9_750_005L;
    // 保存OPERATOR_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OPERATOR_ID = 9_750_006L;
    // 保存DRAFT_PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long DRAFT_PRODUCT_ID = 9_750_010L;
    // 保存PENDING_PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long PENDING_PRODUCT_ID = 9_750_011L;
    // 保存ON_SALE_PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long ON_SALE_PRODUCT_ID = 9_750_012L;
    // 保存OFF_SALE_PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OFF_SALE_PRODUCT_ID = 9_750_013L;
    // 保存DELETED_PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long DELETED_PRODUCT_ID = 9_750_014L;
    // 保存COVER_FILE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long COVER_FILE_ID = 9_750_030L;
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
            .withDatabaseName("smart_mall_admin_product_list_it")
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
        // 写入本组测试需要的分类、商品、身份及关联事实，固定响应排序和版本。
        insertFixtures();
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证后台列表要求目录管理权限，并可返回草稿、待审、在售和下架商品。
    void listRequiresCatalogPermissionAndReturnsAllManagedStatuses() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products"))
                // 断言 HTTP 响应为 401，身份未认证。
                .andExpect(status().isUnauthorized());

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products").with(jwt()))
                // 断言 HTTP 响应为 403，当前身份没有访问权限。
                .andExpect(status().isForbidden())
                // 核对统一响应码为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products")
                        // 为该请求附加指定的测试身份及权限。
                        .with(catalogManager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对总记录数为 4。
                .andExpect(jsonPath("$.data.total").value(4))
                // 核对items 的元素数量为 4。
                .andExpect(jsonPath("$.data.items.length()").value(4))
                // 选择响应中的items[0].id（ID），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data.items[0].id")
                        // 将所选响应字段与本场景预期值比较。
                        .value(Long.toString(OFF_SALE_PRODUCT_ID)))
                // 核对items[0].status（状态）为 "OFF_SALE"。
                .andExpect(jsonPath("$.data.items[0].status").value("OFF_SALE"))
                // 选择响应中的items[1].id（ID），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data.items[1].id")
                        // 将所选响应字段与本场景预期值比较。
                        .value(Long.toString(ON_SALE_PRODUCT_ID)))
                // 核对items[1].skuCount（SKU 数量）为 2。
                .andExpect(jsonPath("$.data.items[1].skuCount").value(2))
                // 核对items[1].price（销售价）为 "199.00"。
                .andExpect(jsonPath("$.data.items[1].price").value("199.00"))
                // 核对items[1].mysqlVersion（MySQL 数据版本）为 7。
                .andExpect(jsonPath("$.data.items[1].mysqlVersion").value(7))
                // 核对items[1].esVersion（搜索索引版本）为 5。
                .andExpect(jsonPath("$.data.items[1].esVersion").value(5))
                // 核对items[2].cover（封面访问地址）为 。
                .andExpect(jsonPath("$.data.items[2].cover").value(
                        "/api/v1/admin/files/" + COVER_FILE_ID + "/content"))
                // 确认响应体不包含应隐藏的对象存储路径、桶名或被过滤记录。
                .andExpect(content().string(not(containsString(
                        // 将测试 ID 转为响应或 SQL 参数使用的十进制字符串。
                        Long.toString(DELETED_PRODUCT_ID)))))
                // 确认响应体不包含应隐藏的对象存储路径、桶名或被过滤记录。
                .andExpect(content().string(not(containsString("private/admin-products/"))))
                // 确认响应体不包含应隐藏的对象存储路径、桶名或被过滤记录。
                .andExpect(content().string(not(containsString("smart-mall-admin-product-test"))));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证后台商品列表的关键词、分类及状态筛选和分页顺序。
    void listFiltersKeywordCategoryStatusAndPaginates() throws Exception {
        var authorized = catalogManager();

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products")
                        // 设置q查询参数，构造筛选、分页或乐观锁输入。
                        .param("q", "Alpha")
                        // 为该请求附加指定的测试身份及权限。
                        .with(authorized))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对总记录数为 2。
                .andExpect(jsonPath("$.data.total").value(2));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products")
                        // 设置q查询参数，构造筛选、分页或乐观锁输入。
                        .param("q", Long.toString(ON_SALE_PRODUCT_ID))
                        // 为该请求附加指定的测试身份及权限。
                        .with(authorized))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对总记录数为 1。
                .andExpect(jsonPath("$.data.total").value(1))
                // 选择响应中的items[0].id（ID），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data.items[0].id")
                        // 将所选响应字段与本场景预期值比较。
                        .value(Long.toString(ON_SALE_PRODUCT_ID)));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products")
                        // 设置分类 ID查询参数，构造筛选、分页或乐观锁输入。
                        .param("categoryId", Long.toString(ROOT_CATEGORY_ID))
                        // 设置状态查询参数，构造筛选、分页或乐观锁输入。
                        .param("status", "ON_SALE")
                        // 为该请求附加指定的测试身份及权限。
                        .with(authorized))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对总记录数为 1。
                .andExpect(jsonPath("$.data.total").value(1))
                // 选择响应中的items[0].id（ID），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data.items[0].id")
                        // 将所选响应字段与本场景预期值比较。
                        .value(Long.toString(ON_SALE_PRODUCT_ID)));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products")
                        // 设置页码查询参数，构造筛选、分页或乐观锁输入。
                        .param("page", "2")
                        // 设置页大小查询参数，构造筛选、分页或乐观锁输入。
                        .param("size", "1")
                        // 为该请求附加指定的测试身份及权限。
                        .with(authorized))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对总记录数为 4。
                .andExpect(jsonPath("$.data.total").value(4))
                // 核对页码为 2。
                .andExpect(jsonPath("$.data.page").value(2))
                // 核对页大小为 1。
                .andExpect(jsonPath("$.data.size").value(1))
                // 选择响应中的items[0].id（ID），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data.items[0].id")
                        // 将所选响应字段与本场景预期值比较。
                        .value(Long.toString(ON_SALE_PRODUCT_ID)));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 分别验证非法分类、未知状态、越界分页及过长关键词都返回参数错误。
    void listRejectsInvalidFilters() throws Exception {
        // 使用给定无效输入调用共用断言，确认参数错误在业务访问之前返回。
        assertBadRequest("categoryId", "not-an-id");
        // 使用给定无效输入调用共用断言，确认参数错误在业务访问之前返回。
        assertBadRequest("status", "ARCHIVED");
        // 使用给定无效输入调用共用断言，确认参数错误在业务访问之前返回。
        assertBadRequest("page", "0");
        // 使用给定无效输入调用共用断言，确认参数错误在业务访问之前返回。
        assertBadRequest("size", "101");
        // 使用给定无效输入调用共用断言，确认参数错误在业务访问之前返回。
        assertBadRequest("q", "x".repeat(201));
    }

    // 使用指定筛选参数请求商品列表，核对 HTTP 400 及统一参数错误码。
    private void assertBadRequest(String name, String value) throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/products")
                        // 设置指定查询参数，构造筛选、分页或乐观锁输入。
                        .param(name, value)
                        // 为该请求附加指定的测试身份及权限。
                        .with(catalogManager()))
                // 断言 HTTP 响应为 400，请求参数无效。
                .andExpect(status().isBadRequest())
                // 核对统一响应码为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    // 写入本组测试需要的分类、商品、身份及关联事实，固定响应排序和版本。
    private void insertFixtures() {
        // 向隔离测试数据库写入分类夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, status)
                VALUES
                  (?, NULL, 'TEST_ADMIN_PRODUCT_ROOT', 'Root category', 1, '/', 'ENABLED'),
                  (?, ?, 'TEST_ADMIN_PRODUCT_CHILD', 'Child category', 2, ?, 'ENABLED'),
                  (?, NULL, 'TEST_ADMIN_PRODUCT_OTHER', 'Other category', 1, '/', 'DISABLED')
                """, ROOT_CATEGORY_ID, CHILD_CATEGORY_ID, ROOT_CATEGORY_ID,
                "/" + ROOT_CATEGORY_ID + "/", OTHER_CATEGORY_ID);
        // 向隔离测试数据库写入品牌夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_brand (id, brand_code, name, status)
                VALUES
                  (?, 'TEST_ADMIN_PRODUCT_BRAND_A', 'Alpha brand', 'ENABLED'),
                  (?, 'TEST_ADMIN_PRODUCT_BRAND_B', 'Beta brand', 'DISABLED')
                """, BRAND_A_ID, BRAND_B_ID);
        // 向隔离测试数据库写入用户夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'admin_product_list_operator', '$2a$12$test-only-unused-hash',
                        'Admin product list operator', 'ACTIVE')
                """, OPERATOR_ID);
        // 向隔离测试数据库写入用户角色关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);

        // 根据传入的状态、版本和更新时间写入商品夹具，用于筛选和排序断言。
        insertProduct(DRAFT_PRODUCT_ID, "TEST-ADMIN-DRAFT", ROOT_CATEGORY_ID, BRAND_A_ID,
                "Alpha draft", "DRAFT", 1, 0, "2026-09-27 10:00:00", false);
        // 根据传入的状态、版本和更新时间写入商品夹具，用于筛选和排序断言。
        insertProduct(PENDING_PRODUCT_ID, "TEST-ADMIN-PENDING", CHILD_CATEGORY_ID, BRAND_A_ID,
                "Alpha pending", "PENDING_REVIEW", 3, 0, "2026-09-27 11:00:00", false);
        // 根据传入的状态、版本和更新时间写入商品夹具，用于筛选和排序断言。
        insertProduct(ON_SALE_PRODUCT_ID, "TEST-ADMIN-ON-SALE", CHILD_CATEGORY_ID, BRAND_B_ID,
                "Public product", "ON_SALE", 7, 5, "2026-09-27 12:00:00", false);
        // 根据传入的状态、版本和更新时间写入商品夹具，用于筛选和排序断言。
        insertProduct(OFF_SALE_PRODUCT_ID, "TEST-ADMIN-OFF-SALE", OTHER_CATEGORY_ID, null,
                "Retired product", "OFF_SALE", 9, 8, "2026-09-27 13:00:00", false);
        // 根据传入的状态、版本和更新时间写入商品夹具，用于筛选和排序断言。
        insertProduct(DELETED_PRODUCT_ID, "TEST-ADMIN-DELETED", OTHER_CATEGORY_ID, null,
                "Deleted product", "DRAFT", 1, 0, "2026-09-27 14:00:00", true);

        // 根据传入价格、状态和规格哈希种子写入一个 SKU 测试夹具。
        insertSku(9_750_020L, PENDING_PRODUCT_ID, "TEST-ADMIN-PENDING-SKU", "pending", "299.00");
        // 根据传入价格、状态和规格哈希种子写入一个 SKU 测试夹具。
        insertSku(9_750_021L, ON_SALE_PRODUCT_ID, "TEST-ADMIN-ON-SALE-A", "on-sale-a", "399.00");
        // 根据传入价格、状态和规格哈希种子写入一个 SKU 测试夹具。
        insertSku(9_750_022L, ON_SALE_PRODUCT_ID, "TEST-ADMIN-ON-SALE-B", "on-sale-b", "199.00");
        // 根据传入价格、状态和规格哈希种子写入一个 SKU 测试夹具。
        insertSku(9_750_023L, DELETED_PRODUCT_ID, "TEST-ADMIN-DELETED-SKU", "deleted", "1.00");

        // 向隔离测试数据库写入文件对象夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES
                  (?, 'smart-mall-admin-product-test', 'private/admin-products/cover.png',
                   'cover.png', 'image/png', 128, UNHEX(SHA2('admin-product-cover', 256)),
                   'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, COVER_FILE_ID, OPERATOR_ID);
        // 向隔离测试数据库写入商品媒体关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order)
                VALUES (97500301, ?, ?, 'IMAGE', 1, 0)
                """, PENDING_PRODUCT_ID, COVER_FILE_ID);
    }

    // 根据传入的状态、版本和更新时间写入商品夹具，用于筛选和排序断言。
    private void insertProduct(long id, String number, long categoryId, Long brandId,
            // 保存title 测试夹具标识或固定输入，供本组用例复用。
            String title, String status, int version, long searchVersion,
            // 保存updatedAt 测试夹具标识或固定输入，供本组用例复用。
            String updatedAt, boolean deleted) {
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, status, version,
                   search_version, created_by, updated_by, updated_at, deleted_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, number, categoryId, brandId, title, status, version, searchVersion,
                OPERATOR_ID, OPERATOR_ID, java.sql.Timestamp.valueOf(updatedAt),
                deleted ? java.sql.Timestamp.valueOf("2026-09-27 14:30:00") : null);
    }

    // 根据传入价格、状态和规格哈希种子写入一个 SKU 测试夹具。
    private void insertSku(long id, long productId, String code, String hashSeed, String price) {
        // 向隔离测试数据库写入SKU夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status)
                VALUES (?, ?, ?, JSON_OBJECT(), UNHEX(SHA2(?, 256)), ?, 'ENABLED')
                """, id, productId, code, hashSeed, price);
    }

    // 按表之间的引用顺序清除本组测试夹具，供测试重建数据使用。
    private void deleteTestData() {
        // 仅按本组测试条件清除商品媒体关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = 97500301");
        // 仅按本组测试条件清除文件对象夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", COVER_FILE_ID);
        // 仅按本组测试条件清除SKU夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id BETWEEN 9750020 AND 9750023");
        // 仅按本组测试条件清除商品夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id BETWEEN 9750010 AND 9750014");
        // 仅按本组测试条件清除品牌夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_brand WHERE id IN (?, ?)", BRAND_A_ID, BRAND_B_ID);
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CHILD_CATEGORY_ID);
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id IN (?, ?)",
                ROOT_CATEGORY_ID, OTHER_CATEGORY_ID);
        // 仅按本组测试条件清除用户角色关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        // 仅按本组测试条件清除用户夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
    }

    // 生成目录管理员测试身份，供后台接口的授权请求复用。
    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor catalogManager() {
        // 返回可附加到请求上的测试 JWT 身份。
        return jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                // 为测试请求声明 catalog:manage 权限，使请求进入实际业务授权检查。
                .authorities(new SimpleGrantedAuthority("catalog:manage"));
    }

    // 将固定测试字符串按 UTF-8 编码后转成 Base64，满足测试配置的密钥格式要求。
    private static String base64(String value) {
        // 返回固定输入的 UTF-8 Base64 编码，用于测试配置。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
