// 本文件属于履约模块的测试或模块根包。
package com.example.smartmall.fulfillment;

// 引入 containsString，供本文件的业务数据访问或测试协作使用。
import static org.hamcrest.Matchers.containsString;
// 引入 not，供本文件的业务数据访问或测试协作使用。
import static org.hamcrest.Matchers.not;
// 使用 jwt 构造测试请求的登录身份。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 使用 get 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 使用 content 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
// 使用 jsonPath 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status，用于当前状态。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 JwtTestKeys，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.test.JwtTestKeys;
// 引入 StandardCharsets，供本文件的业务数据访问或测试协作使用。
import java.nio.charset.StandardCharsets;
// 使用 Base64 保存集合可选结果或处理编码。
import java.util.Base64;
// 使用 BeforeEach 声明测试及其执行准备。
import org.junit.jupiter.api.BeforeEach;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;
// 引入 Autowired，供本文件的业务数据访问或测试协作使用。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 AutoConfigureMockMvc，供本文件的业务数据访问或测试协作使用。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 引入 SpringBootTest，供本文件的业务数据访问或测试协作使用。
import org.springframework.boot.test.context.SpringBootTest;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 SimpleGrantedAuthority，用于赋给测试登录身份的一项角色或权限声明。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 使用 DynamicPropertyRegistry 驱动集成测试上下文与 HTTP 请求。
import org.springframework.test.context.DynamicPropertyRegistry;
// 使用 DynamicPropertySource 驱动集成测试上下文与 HTTP 请求。
import org.springframework.test.context.DynamicPropertySource;
// 使用 MockMvc 驱动集成测试上下文与 HTTP 请求。
import org.springframework.test.web.servlet.MockMvc;
// 引入 MySQLContainer，用于集成测试专用 MySQL 依赖容器及连接参数。
import org.testcontainers.containers.MySQLContainer;
// 使用 Container 配置集成测试的容器依赖。
import org.testcontainers.junit.jupiter.Container;
// 使用 Testcontainers 配置集成测试的容器依赖。
import org.testcontainers.junit.jupiter.Testcontainers;
// 使用 DockerImageName 配置集成测试的容器依赖。
import org.testcontainers.utility.DockerImageName;

// 启动测试应用上下文验证真实组件协作。
@SpringBootTest
// 注入模拟 HTTP 调用入口以验证接口行为。
@AutoConfigureMockMvc
// 启用容器依赖支持，并按声明决定缺少 Docker 时的行为。
@Testcontainers
// 验证 InventoryRead 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class InventoryReadIT {

    // 准备测试履约用户编号：9_828_000_000_000_001L 这一固定数值。
    private static final long FULFILLMENT_USER_ID = 9_828_000_000_000_001L;
    // 准备测试管理员用户编号：9_828_000_000_000_002L 这一固定数值。
    private static final long ADMIN_USER_ID = 9_828_000_000_000_002L;
    // 准备测试分类编号：9_828_000_000_000_010L 这一固定数值。
    private static final long CATEGORY_ID = 9_828_000_000_000_010L;
    // 准备测试商品编号：9_828_000_000_000_011L 这一固定数值。
    private static final long PRODUCT_ID = 9_828_000_000_000_011L;
    // 准备测试规格一编号：9_828_000_000_000_012L 这一固定数值。
    private static final long SKU_ONE_ID = 9_828_000_000_000_012L;
    // 准备测试规格二编号：9_828_000_000_000_013L 这一固定数值。
    private static final long SKU_TWO_ID = 9_828_000_000_000_013L;
    // 准备测试仓库一编号：9_828_000_000_000_020L 这一固定数值。
    private static final long WAREHOUSE_ONE_ID = 9_828_000_000_000_020L;
    // 准备测试仓库二编号：9_828_000_000_000_021L 这一固定数值。
    private static final long WAREHOUSE_TWO_ID = 9_828_000_000_000_021L;
    // 准备测试库存一编号：9_828_000_000_000_030L 这一固定数值。
    private static final long INVENTORY_ONE_ID = 9_828_000_000_000_030L;
    // 准备测试库存二编号：9_828_000_000_000_031L 这一固定数值。
    private static final long INVENTORY_TWO_ID = 9_828_000_000_000_031L;
    // 准备测试库存三编号：9_828_000_000_000_032L 这一固定数值。
    private static final long INVENTORY_THREE_ID = 9_828_000_000_000_032L;
    // 准备测试流水一编号：9_828_000_000_000_040L 这一固定数值。
    private static final long LOG_ONE_ID = 9_828_000_000_000_040L;
    // 准备测试流水二编号：9_828_000_000_000_041L 这一固定数值。
    private static final long LOG_TWO_ID = 9_828_000_000_000_041L;
    // 准备仅用于该测试的固定加密字节配置：把测试字节转成 Base64 文本用于组装固定测试密钥所得结果。
    private static final String ENCRYPTION_KEY = base64(
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "0123456789abcdef0123456789abcdef");
    // 准备仅用于该测试的固定摘要字节配置：把测试字节转成 Base64 文本用于组装固定测试密钥所得结果。
    private static final String HMAC_KEY = base64(
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "abcdef0123456789abcdef0123456789");

    // 由测试容器扩展管理该依赖的生命周期。
    @Container
    // 创建集成测试使用的 MySQL 容器：集成测试专用 MySQL 依赖容器及连接参数。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 在当前参数位置传入当前测试声明的固定版本依赖镜像。
            DockerImageName.parse("mysql:8.0.36"))
            // 测试容器仅使用本机已有镜像，禁止测试时自动拉取。
            .withImagePullPolicy(name -> false)
            // 指定该集成测试独立使用的数据库名称。
            .withDatabaseName("smart_mall_inventory_read_it")
            // 配置本测试专用数据库连接账号，供容器和应用测试连接使用。
            .withUsername("smart_mall_test")
            // 配置本测试专用数据库连接账号，供容器和应用测试连接使用。
            .withPassword("smart_mall_test_password");

    // 把容器动态连接参数注册到测试应用配置。
    @DynamicPropertySource
    // 把测试容器地址与测试配置注册到 Spring 环境，不在此方法中执行业务请求。
    static void registerProperties(DynamicPropertyRegistry registry) {
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("management.health.redis.enabled", () -> "false");
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    // 由 Spring 测试容器注入真实组件或模拟 HTTP 入口。
    @Autowired
    // 声明模拟 HTTP 测试入口。
    private MockMvc mockMvc;

    // 由 Spring 测试容器注入真实组件或模拟 HTTP 入口。
    @Autowired
    // 声明JDBC 参数化查询与写入入口。
    private JdbcTemplate jdbcTemplate;

    // 在每个测试前重新准备身份依赖或数据库样本。
    @BeforeEach
    // 调用原有样本清理和重建逻辑，让每个集成场景从确定数据开始。
    void resetState() {
        // 在当前参数位置传入按外键依赖顺序清理本测试写入的样本数据；这是原有测试清理方法所得结果。
        deleteFixtures();
        // 在当前参数位置传入写入该集成场景需要的用户权限仓库商品库存和订单样本所得结果。
        insertFixtures();
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证库存读取要求已认证且具备库存管理权限。
    void requiresAuthenticationAndInventoryPermission() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isUnauthorized())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(jwt().jwt(token -> token.subject(
                                // 在当前参数位置传入指定测试账号或仓库编号的十进制文本。
                                Long.toString(FULFILLMENT_USER_ID)))))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证履约员工只能读取已分配仓库的库存。
    void fulfillmentOperatorOnlyReadsAssignedWarehouse() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/warehouses").with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items.length()").value(1))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].id")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(WAREHOUSE_ONE_ID)));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory").with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].warehouse.id")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(WAREHOUSE_ONE_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].onHandQuantity").value(20))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].reservedQuantity").value(4))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].availableQuantity").value(16))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].version").value(7))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(content().string(not(containsString(
                        // 在当前参数位置传入指定测试账号或仓库编号的十进制文本。
                        Long.toString(WAREHOUSE_TWO_ID)))));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory")
                        // 设置仓库编号查询参数，验证对应筛选或参数边界。
                        .param("warehouseId", Long.toString(WAREHOUSE_TWO_ID))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(0))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证平台管理员可读取并筛选全部仓库。
    void platformAdministratorCanReadAndFilterAllWarehouses() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/warehouses").with(platformAdministrator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items.length()").value(2));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory")
                        // 设置仓库编号查询参数，验证对应筛选或参数边界。
                        .param("warehouseId", Long.toString(WAREHOUSE_TWO_ID))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(platformAdministrator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(1))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].id")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(INVENTORY_THREE_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].warehouse.status")
                        // 核验 JSON 字段的预期值。
                        .value("DISABLED"));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证库存流水按时间倒序稳定返回且隐藏其他仓库记录。
    void readsAccessibleLedgerInFixedNewestFirstOrderAndHidesOtherWarehouse()
            // 接收 Exception，作为当前调用或记录的数据。
            throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory/{inventoryId}/logs", INVENTORY_ONE_ID)
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.inventoryId")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(INVENTORY_ONE_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(LOG_TWO_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].businessType").value("RELEASE"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].deltaReserved").value(-2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[1].businessType").value("RESERVE"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory/{inventoryId}/logs", INVENTORY_THREE_ID)
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isNotFound())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证筛选参数符合边界且关键字使用绑定参数，不改变 SQL 结构。
    void validatesFiltersAndBindsKeywordWithoutChangingSql() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory")
                        // 设置请求页码查询参数，验证对应筛选或参数边界。
                        .param("page", "0")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory")
                        // 设置每页条数查询参数，验证对应筛选或参数边界。
                        .param("size", "101")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory")
                        // 设置仓库编号查询参数，验证对应筛选或参数边界。
                        .param("warehouseId", "not-an-id")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory")
                        // 设置搜索关键字查询参数，验证对应筛选或参数边界。
                        .param("q", "%' OR 1=1 --")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(0));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/inventory")
                        // 设置搜索关键字查询参数，验证对应筛选或参数边界。
                        .param("q", "Demo product")
                        // 设置请求页码查询参数，验证对应筛选或参数边界。
                        .param("page", "2")
                        // 设置每页条数查询参数，验证对应筛选或参数边界。
                        .param("size", "1")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.page").value(2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items.length()").value(1));
    }

    // 声明返回模拟 HTTP 请求身份处理器的方法类型。
    private org.springframework.security.test.web.servlet.request
            // 构造仅具备履约相关声明权限的测试员工身份。
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor fulfillmentOperator() {
        // 返回验证jwt所得结果。
        return jwt()
                // 将测试身份的用户编号放入令牌 subject 声明。
                .jwt(token -> token.subject(Long.toString(FULFILLMENT_USER_ID)))
                // 为测试令牌声明角色和权限；是否可操作仍由服务实时数据库复验决定。
                .authorities(
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"),
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("inventory:manage"));
    }

    // 声明返回模拟 HTTP 请求身份处理器的方法类型。
    private org.springframework.security.test.web.servlet.request
            // 构造带管理员角色和测试权限的请求身份。
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor platformAdministrator() {
        // 返回验证jwt所得结果。
        return jwt()
                // 将测试身份的用户编号放入令牌 subject 声明。
                .jwt(token -> token.subject(Long.toString(ADMIN_USER_ID)))
                // 为测试令牌声明角色和权限；是否可操作仍由服务实时数据库复验决定。
                .authorities(
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"),
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("inventory:manage"));
    }

    // 写入该集成场景需要的用户权限仓库商品库存和订单样本。
    private void insertFixtures() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES
                  (?, 'inventory_fulfillment_test', '$2a$12$test-only-unused-hash',
                   'Inventory fulfillment test', 'ACTIVE'),
                  (?, 'inventory_admin_test', '$2a$12$test-only-unused-hash',
                   'Inventory admin test', 'ACTIVE')
                """, FULFILLMENT_USER_ID, ADMIN_USER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户角色关联表、角色表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'FULFILLMENT_OPERATOR'
                """, FULFILLMENT_USER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户角色关联表、角色表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN'
                """, ADMIN_USER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：商品分类表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, status)
                VALUES (?, NULL, 'TEST_INVENTORY_ROOT', 'Inventory root', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：商品表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-INVENTORY-PRODUCT', ?, 'Demo product', 'ON_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, ADMIN_USER_ID, ADMIN_USER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：规格商品表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status)
                VALUES
                  (?, ?, 'TEST-INVENTORY-SKU-A', JSON_OBJECT(),
                   UNHEX(SHA2('inventory-sku-a', 256)), 99.00, 'ENABLED'),
                  (?, ?, 'TEST-INVENTORY-SKU-B', JSON_OBJECT(),
                   UNHEX(SHA2('inventory-sku-b', 256)), 199.00, 'ENABLED')
                """, SKU_ONE_ID, PRODUCT_ID, SKU_TWO_ID, PRODUCT_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：仓库表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse
                  (id, warehouse_code, name, region_code, status)
                VALUES
                  (?, 'TEST-WH-A', 'Alpha warehouse', 'CN-HB', 'ENABLED'),
                  (?, 'TEST-WH-B', 'Beta warehouse', 'CN-SH', 'DISABLED')
                """, WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户仓库分配表；问号参数由调用处按顺序绑定。
        // 普通账号仅匹配其当前分配的仓库。
        jdbcTemplate.update("""
                INSERT INTO sys_user_warehouse (user_id, warehouse_id, assigned_by)
                VALUES (?, ?, ?)
                """, FULFILLMENT_USER_ID, WAREHOUSE_ONE_ID, ADMIN_USER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：库存余额表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version, updated_at)
                VALUES
                  (?, ?, ?, 20, 4, 7, '2026-10-02 10:00:00'),
                  (?, ?, ?, 5, 0, 2, '2026-10-02 11:00:00'),
                  (?, ?, ?, 30, 3, 4, '2026-10-02 12:00:00')
                """,
                // 按调用顺序传入测试库存一编号、测试仓库一编号、测试规格一编号。
                INVENTORY_ONE_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID,
                // 按调用顺序传入测试库存二编号、测试仓库一编号、测试规格二编号。
                INVENTORY_TWO_ID, WAREHOUSE_ONE_ID, SKU_TWO_ID,
                // 按调用顺序传入测试库存三编号、测试仓库二编号、测试规格一编号。
                INVENTORY_THREE_ID, WAREHOUSE_TWO_ID, SKU_ONE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：库存变更流水表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id, created_at)
                VALUES
                  (?, ?, ?, 'RESERVE', 'inventory-read-it-reserve',
                   0, 2, 20, 20, 2, 4, 'Test reservation', ?,
                   '01J00000000000000000000001', '2026-10-02 10:10:00'),
                  (?, ?, ?, 'RELEASE', 'inventory-read-it-release',
                   0, -2, 20, 20, 4, 2, 'Test release', ?,
                   '01J00000000000000000000002', '2026-10-02 10:20:00')
                """,
                // 按调用顺序传入测试流水一编号、测试仓库一编号、测试规格一编号、测试履约用户编号。
                LOG_ONE_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID, FULFILLMENT_USER_ID,
                // 按调用顺序传入测试流水二编号、测试仓库一编号、测试规格一编号、测试履约用户编号。
                LOG_TWO_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID, FULFILLMENT_USER_ID);
    }

    // 按外键依赖顺序清理本测试写入的样本数据；这是原有测试清理方法。
    private void deleteFixtures() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_inventory_log WHERE id IN (?, ?)",
                // 按调用顺序传入测试流水一编号、测试流水二编号。
                LOG_ONE_ID, LOG_TWO_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id IN (?, ?, ?)",
                // 按调用顺序传入测试库存一编号、测试库存二编号、测试库存三编号。
                INVENTORY_ONE_ID, INVENTORY_TWO_ID, INVENTORY_THREE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM sys_user_warehouse WHERE user_id = ?",
                // 在当前参数位置传入测试履约用户编号。
                FULFILLMENT_USER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id IN (?, ?)",
                // 按调用顺序传入测试仓库一编号、测试仓库二编号。
                WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id IN (?, ?)",
                // 按调用顺序传入测试规格一编号、测试规格二编号。
                SKU_ONE_ID, SKU_TWO_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)",
                // 按调用顺序传入测试履约用户编号、测试管理员用户编号。
                FULFILLMENT_USER_ID, ADMIN_USER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?)",
                // 按调用顺序传入测试履约用户编号、测试管理员用户编号。
                FULFILLMENT_USER_ID, ADMIN_USER_ID);
    }

    // 把测试字节转成 Base64 文本用于组装固定测试密钥。
    private static String base64(String value) {
        // 返回将字节编码为字符串供凭证或测试配置使用所得结果。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
