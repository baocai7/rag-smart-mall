// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 Hamcrest 匹配器 hasItem，辅助检查响应内容和集合。
import static org.hamcrest.Matchers.hasItem;
// 引入 Hamcrest 匹配器 not，辅助检查响应内容和集合。
import static org.hamcrest.Matchers.not;
// 引入 APPLICATION_JSON，支持本组测试的输入构造或结果核对。
import static org.springframework.http.MediaType.APPLICATION_JSON;
// 引入测试请求身份或安全处理器 csrf。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
// 引入测试请求身份或安全处理器 jwt。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 DELETE 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
// 引入 GET 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
// 验证分类树查询及后台分类维护接口的业务行为、错误边界及返回数据。
class CategoryIT {

    // 保存ROOT_B_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long ROOT_B_ID = 9_500_001L;
    // 保存ROOT_A_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long ROOT_A_ID = 9_500_002L;
    // 保存CHILD_Z_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long CHILD_Z_ID = 9_500_003L;
    // 保存CHILD_A_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long CHILD_A_ID = 9_500_004L;
    // 保存DISABLED_CHILD_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long DISABLED_CHILD_ID = 9_500_005L;
    // 保存DELETED_CHILD_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long DELETED_CHILD_ID = 9_500_006L;
    // 保存DISABLED_ROOT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long DISABLED_ROOT_ID = 9_500_007L;
    // 保存HIDDEN_DESCENDANT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long HIDDEN_DESCENDANT_ID = 9_500_008L;
    // 保存GRANDCHILD_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long GRANDCHILD_ID = 9_500_009L;
    // 保存OPERATOR_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long OPERATOR_ID = 9_500_101L;
    // 保存PRODUCT_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long PRODUCT_ID = 9_500_102L;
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
            .withDatabaseName("smart_mall_category_it")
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
        // 清除本组测试商品及操作人关联，为分类夹具重建准备空状态。
        deleteTestProductData();
        // 先清理测试子节点再清理根节点，避免分类自引用阻碍夹具重建。
        deleteTestCategories();
        // 向隔离测试数据库写入分类夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, sort_order, status, deleted_at)
                VALUES
                  (?, NULL, 'TEST_ROOT_B', 'Beta root', 1, '/', 5, 'ENABLED', NULL),
                  (?, NULL, 'TEST_ROOT_A', 'Alpha root', 1, '/', 20, 'ENABLED', NULL),
                  (?, ?, 'TEST_CHILD_Z', 'Zulu child', 2, '/9500002/', 10, 'ENABLED', NULL),
                  (?, ?, 'TEST_CHILD_A', 'Alpha child', 2, '/9500002/', 10, 'ENABLED', NULL),
                  (?, ?, 'TEST_DISABLED_CHILD', 'Disabled child', 2, '/9500002/', 1, 'DISABLED', NULL),
                  (?, ?, 'TEST_DELETED_CHILD', 'Deleted child', 2, '/9500002/', 1, 'ENABLED', CURRENT_TIMESTAMP(3)),
                  (?, NULL, 'TEST_DISABLED_ROOT', 'Disabled root', 1, '/', 1, 'DISABLED', NULL),
                  (?, ?, 'TEST_HIDDEN_DESCENDANT', 'Hidden descendant', 2, '/9500007/', 1, 'ENABLED', NULL),
                  (?, ?, 'TEST_GRANDCHILD', 'Grandchild', 3, '/9500002/9500004/', 1, 'ENABLED', NULL)
                """,
                ROOT_B_ID,
                ROOT_A_ID,
                CHILD_Z_ID, ROOT_A_ID,
                CHILD_A_ID, ROOT_A_ID,
                DISABLED_CHILD_ID, ROOT_A_ID,
                DELETED_CHILD_ID, ROOT_A_ID,
                DISABLED_ROOT_ID,
                HIDDEN_DESCENDANT_ID, DISABLED_ROOT_ID,
                GRANDCHILD_ID, CHILD_A_ID);
        // 向隔离测试数据库写入用户夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'category_operator_test', '$2a$12$test-only-unused-hash',
                        'Category operator', 'ACTIVE')
                """, OPERATOR_ID);
        // 向隔离测试数据库写入用户角色关联夹具，供当前场景读取或修改。
        jdbcTemplate.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",
                OPERATOR_ID);
        // 向隔离测试数据库写入商品夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-CATEGORY-PRODUCT', ?, 'Category count product', 'DRAFT', ?, ?)
                """, PRODUCT_ID, CHILD_A_ID, OPERATOR_ID, OPERATOR_ID);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证公开分类树只包含整条祖先链可见的节点，并按排序值及编码稳定输出。
    void publicTreeReturnsOnlyVisibleAncestryInStableOrder() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/categories"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对统一响应码为 "0"。
                .andExpect(jsonPath("$.code").value("0"))
                // 核对length()为 2。
                .andExpect(jsonPath("$.data.length()").value(2))
                // 核对数据[0].id（ID）为 Long.toString(ROOT_B_ID。
                .andExpect(jsonPath("$.data[0].id").value(Long.toString(ROOT_B_ID)))
                // 核对数据[0].code（编码）为 "TEST_ROOT_B"。
                .andExpect(jsonPath("$.data[0].code").value("TEST_ROOT_B"))
                // 核对数据[0].level（分类层级）为 1。
                .andExpect(jsonPath("$.data[0].level").value(1))
                // 核对数据[0].children 的元素数量为 0。
                .andExpect(jsonPath("$.data[0].children.length()").value(0))
                // 核对数据[1].code（编码）为 "TEST_ROOT_A"。
                .andExpect(jsonPath("$.data[1].code").value("TEST_ROOT_A"))
                // 核对数据[1].children 的元素数量为 2。
                .andExpect(jsonPath("$.data[1].children.length()").value(2))
                // 核对数据[1].children[0].code（编码）为 "TEST_CHILD_A"。
                .andExpect(jsonPath("$.data[1].children[0].code").value("TEST_CHILD_A"))
                // 核对数据[1].children[1].code（编码）为 "TEST_CHILD_Z"。
                .andExpect(jsonPath("$.data[1].children[1].code").value("TEST_CHILD_Z"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证目录为空时分类树响应仍为成功且数据是空数组。
    void emptyCatalogReturnsEmptyArray() throws Exception {
        // 清除本组测试商品及操作人关联，为分类夹具重建准备空状态。
        deleteTestProductData();
        // 先清理测试子节点再清理根节点，避免分类自引用阻碍夹具重建。
        deleteTestCategories();

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/categories"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对length()为 0。
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证后台分类列表必须有目录管理权限，并包含停用节点及管理字段。
    void adminListRequiresCatalogManageAndReturnsManagementFields() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/categories"))
                // 断言 HTTP 响应为 401，身份未认证。
                .andExpect(status().isUnauthorized())
                // 核对统一响应码为 "ERR-004"。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/categories")
                        // 为该请求附加指定的测试身份及权限。
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read"))))
                // 断言 HTTP 响应为 403，当前身份没有访问权限。
                .andExpect(status().isForbidden())
                // 核对统一响应码为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/categories")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对length()为 8。
                .andExpect(jsonPath("$.data.length()").value(8))
                // 选择响应中的数据[*].code（编码），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data[*].code", hasItem("TEST_DISABLED_ROOT")))
                // 选择响应中的指定 JSON 路径，核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath(
                        "$.data[?(@.code == 'TEST_DISABLED_ROOT')].enabled", hasItem(false)))
                // 选择响应中的指定 JSON 路径，核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath(
                        "$.data[?(@.code == 'TEST_CHILD_A')].productCount", hasItem(1)))
                // 选择响应中的指定 JSON 路径，核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath(
                        "$.data[?(@.code == 'TEST_CHILD_A')].version", hasItem(0)))
                // 选择响应中的数据[*].code（编码），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data[*].code", not(hasItem("TEST_DELETED_CHILD"))));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证后台可创建停用分类、规范化更新字段并通过版本号拒绝并发覆盖。
    void adminCanCreateAndUpdateCategoryWithOptimisticLock() throws Exception {
        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/categories")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("""
                                {"code":" new_category ","name":" New category ","sort":3}
                                """))
                // 断言 HTTP 响应为 201，资源创建成功。
                .andExpect(status().isCreated())
                // 核对 Location 响应头指向新创建的资源地址。
                .andExpect(header().string("Location", org.hamcrest.Matchers.matchesPattern(
                        ".*/api/v1/admin/categories/[0-9]+")))
                // 核对编码为 "NEW_CATEGORY"。
                .andExpect(jsonPath("$.data.code").value("NEW_CATEGORY"))
                // 核对名称为 "New category"。
                .andExpect(jsonPath("$.data.name").value("New category"))
                // 核对启用标记为 false。
                .andExpect(jsonPath("$.data.enabled").value(false))
                // 核对分类层级为 1。
                .andExpect(jsonPath("$.data.level").value(1))
                // 核对乐观锁版本为 0。
                .andExpect(jsonPath("$.data.version").value(0));

        // 通过 MockMvc 执行POST 测试请求，随后核对接口响应。
        mockMvc.perform(post("/api/v1/admin/categories")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"code\":\"TEST_ROOT_A\",\"name\":\"Duplicate\"}"))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}", CHILD_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"name\":\" Renamed child \",\"sort\":4,\"version\":0}"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对名称为 "Renamed child"。
                .andExpect(jsonPath("$.data.name").value("Renamed child"))
                // 核对排序值为 4。
                .andExpect(jsonPath("$.data.sort").value(4))
                // 核对乐观锁版本为 1。
                .andExpect(jsonPath("$.data.version").value(1));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}", CHILD_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"name\":\"Stale\",\"version\":0}"))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证移动分类同步重写后代层级路径与版本，同时拒绝形成分类环。
    void movingCategoryRewritesDescendantHierarchyAndRejectsCycles() throws Exception {
        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}", CHILD_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"parentId\":\"9500001\",\"version\":0}"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对父分类 ID为 Long.toString(ROOT_B_ID。
                .andExpect(jsonPath("$.data.parentId").value(Long.toString(ROOT_B_ID)))
                // 核对分类层级为 2。
                .andExpect(jsonPath("$.data.level").value(2))
                // 核对乐观锁版本为 1。
                .andExpect(jsonPath("$.data.version").value(1));

        // 执行测试 SQL，构造本用例的数据库状态。
        org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForObject(
                "SELECT path FROM mall_category WHERE id = ?", String.class, CHILD_A_ID))
                // 核对提取出的字段与给定预期值一致。
                .isEqualTo("/9500001/");
        // 执行测试 SQL，构造本用例的数据库状态。
        org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForObject(
                "SELECT level FROM mall_category WHERE id = ?", Integer.class, GRANDCHILD_ID))
                // 核对提取出的字段与给定预期值一致。
                .isEqualTo(3);
        // 执行测试 SQL，构造本用例的数据库状态。
        org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForObject(
                "SELECT path FROM mall_category WHERE id = ?", String.class, GRANDCHILD_ID))
                // 核对提取出的字段与给定预期值一致。
                .isEqualTo("/9500001/9500004/");
        // 执行测试 SQL，构造本用例的数据库状态。
        org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForObject(
                "SELECT version FROM mall_category WHERE id = ?", Integer.class, GRANDCHILD_ID))
                // 核对提取出的字段与给定预期值一致。
                .isEqualTo(1);

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}", ROOT_B_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"parentId\":\"9500004\",\"version\":0}"))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证分类启停要求祖先链一致，并通过当前版本阻止并发覆盖及不合法迁移。
    void statusChangesRequireConsistentAncestorChainAndOptimisticVersion() throws Exception {
        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", DISABLED_CHILD_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:read")))
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"enabled\":true,\"version\":0}"))
                // 断言 HTTP 响应为 403，当前身份没有访问权限。
                .andExpect(status().isForbidden())
                // 核对统一响应码为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", HIDDEN_DESCENDANT_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"enabled\":true,\"version\":0}"))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 改写分类路径，构造祖先链不一致的异常事实。
        jdbcTemplate.update("UPDATE mall_category SET path = '/9500001/' WHERE id = ?",
                DISABLED_CHILD_ID);
        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", DISABLED_CHILD_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"enabled\":true,\"version\":0}"))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", GRANDCHILD_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"enabled\":false,\"version\":0}"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对启用标记为 false。
                .andExpect(jsonPath("$.data.enabled").value(false))
                // 核对乐观锁版本为 1。
                .andExpect(jsonPath("$.data.version").value(1));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", CHILD_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"enabled\":false,\"version\":0}"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对启用标记为 false。
                .andExpect(jsonPath("$.data.enabled").value(false))
                // 核对乐观锁版本为 1。
                .andExpect(jsonPath("$.data.version").value(1));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", CHILD_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"enabled\":true,\"version\":0}"))
                // 断言 HTTP 响应为 409，版本或唯一性冲突。
                .andExpect(status().isConflict())
                // 核对统一响应码为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}", CHILD_Z_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"parentId\":\"9500007\",\"version\":0}"))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证分类删除使用软删除，并被子分类或商品引用等业务约束阻止。
    void deleteIsSoftAndBlockedByChildrenOrProducts() throws Exception {
        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", DISABLED_ROOT_ID)
                        // 设置乐观锁版本查询参数，构造筛选、分页或乐观锁输入。
                        .queryParam("version", "0")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf()))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", CHILD_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"enabled\":false,\"version\":0}"))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", GRANDCHILD_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"enabled\":false,\"version\":0}"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk());

        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", GRANDCHILD_ID)
                        // 设置乐观锁版本查询参数，构造筛选、分页或乐观锁输入。
                        .queryParam("version", "1")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf()))
                // 断言 HTTP 响应为 204，删除成功且无响应数据。
                .andExpect(status().isNoContent());

        // 通过 MockMvc 执行PATCH 测试请求，随后核对接口响应。
        mockMvc.perform(patch("/api/v1/admin/categories/{id}/status", CHILD_A_ID)
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf())
                        // 将请求体声明为 JSON，进入对应控制器的请求反序列化流程。
                        .contentType(APPLICATION_JSON)
                        // 设置本场景的请求 JSON，保留待验证的字段、空值和版本信息。
                        .content("{\"enabled\":false,\"version\":0}"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk());

        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", CHILD_A_ID)
                        // 设置乐观锁版本查询参数，构造筛选、分页或乐观锁输入。
                        .queryParam("version", "1")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf()))
                // 断言 HTTP 响应为 422，业务约束不允许本次操作。
                .andExpect(status().isUnprocessableEntity())
                // 核对统一响应码为 "ERR-007"。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 通过 MockMvc 执行DELETE 测试请求，随后核对接口响应。
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", DISABLED_CHILD_ID)
                        // 设置乐观锁版本查询参数，构造筛选、分页或乐观锁输入。
                        .queryParam("version", "0")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager())
                        // 为该请求附加CSRF 测试令牌。
                        .with(csrf()))
                // 断言 HTTP 响应为 204，删除成功且无响应数据。
                .andExpect(status().isNoContent());

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/admin/categories")
                        // 为该请求附加指定的测试身份及权限。
                        .with(manager()))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 选择响应中的数据[*].code（编码），核对其内容、类型或集合匹配条件。
                .andExpect(jsonPath("$.data[*].code", not(hasItem("TEST_DISABLED_CHILD"))));
    }

    // 清除本组测试商品及操作人关联，为分类夹具重建准备空状态。
    private void deleteTestProductData() {
        // 仅按本组测试条件清除商品夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        // 仅按本组测试条件清除用户角色关联夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", OPERATOR_ID);
        // 仅按本组测试条件清除用户夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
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

    // 先清理测试子节点再清理根节点，避免分类自引用阻碍夹具重建。
    private void deleteTestCategories() {
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category WHERE category_code = 'NEW_CATEGORY'");
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", GRANDCHILD_ID);
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("""
                DELETE FROM mall_category
                WHERE id IN (?, ?, ?, ?, ?, ?)
                """, CHILD_Z_ID, CHILD_A_ID, DISABLED_CHILD_ID, DELETED_CHILD_ID,
                HIDDEN_DESCENDANT_ID, 9_500_010L);
        // 仅按本组测试条件清除分类夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("""
                DELETE FROM mall_category
                WHERE id IN (?, ?, ?)
                """, ROOT_B_ID, ROOT_A_ID, DISABLED_ROOT_ID);
    }

    // 将固定测试字符串按 UTF-8 编码后转成 Base64，满足测试配置的密钥格式要求。
    private static String base64(String value) {
        // 返回固定输入的 UTF-8 Base64 编码，用于测试配置。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
