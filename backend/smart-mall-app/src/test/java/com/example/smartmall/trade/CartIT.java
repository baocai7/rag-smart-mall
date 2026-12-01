// 本文件属于交易模块的测试或模块根包。
package com.example.smartmall.trade;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 jwt 构造测试请求的登录身份。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 使用 delete 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
// 使用 get 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 使用 patch 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
// 使用 post 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 header，用于当前订单仓库分组头。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 使用 jsonPath 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status，用于当前状态。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 JwtTestKeys，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.test.JwtTestKeys;
// 引入 CartService，用于协调本人购物车读写，复验实时顾客权限与商品库存，返回重新计算的购物车。
import com.example.smartmall.trade.application.CartService;
// 使用 JsonNode 解析或生成 JSON 数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper，用于将快照事件或测试载荷转换为 JSON 的工具。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 StandardCharsets，供本文件的业务数据访问或测试协作使用。
import java.nio.charset.StandardCharsets;
// 使用 Base64 保存集合可选结果或处理编码。
import java.util.Base64;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Set 保存集合可选结果或处理编码。
import java.util.Set;
// 引入 CountDownLatch，用于并发测试同步门闩，协调各请求准备完成与同时开始。
import java.util.concurrent.CountDownLatch;
// 使用 ExecutorService 控制并发测试与跨调用可见的状态。
import java.util.concurrent.ExecutorService;
// 使用 Executors 控制并发测试与跨调用可见的状态。
import java.util.concurrent.Executors;
// 使用 Future 控制并发测试与跨调用可见的状态。
import java.util.concurrent.Future;
// 使用 TimeUnit 控制并发测试与跨调用可见的状态。
import java.util.concurrent.TimeUnit;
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
// 使用 StringRedisTemplate 存储预览快照或协调下单锁。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 HttpHeaders，供本文件的业务数据访问或测试协作使用。
import org.springframework.http.HttpHeaders;
// 引入 MediaType，供本文件的业务数据访问或测试协作使用。
import org.springframework.http.MediaType;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 SimpleGrantedAuthority，用于赋给测试登录身份的一项角色或权限声明。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 使用 SecurityContextHolder 限制接口权限或表达请求认证信息。
import org.springframework.security.core.context.SecurityContextHolder;
// 使用 Jwt 限制接口权限或表达请求认证信息。
import org.springframework.security.oauth2.jwt.Jwt;
// 引入 JwtAuthenticationToken，用于将测试令牌与权限列表包装为认证主体。
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
// 使用 DynamicPropertyRegistry 驱动集成测试上下文与 HTTP 请求。
import org.springframework.test.context.DynamicPropertyRegistry;
// 使用 DynamicPropertySource 驱动集成测试上下文与 HTTP 请求。
import org.springframework.test.context.DynamicPropertySource;
// 使用 MockMvc 驱动集成测试上下文与 HTTP 请求。
import org.springframework.test.web.servlet.MockMvc;
// 使用 MvcResult 驱动集成测试上下文与 HTTP 请求。
import org.springframework.test.web.servlet.MvcResult;
// 引入 GenericContainer，用于集成测试所需的外部依赖容器。
import org.testcontainers.containers.GenericContainer;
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
// 验证 Cart 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class CartIT {

    // 准备测试商品所有者编号：9_800_000_000_000_001L 这一固定数值。
    private static final long OWNER_ID = 9_800_000_000_000_001L;
    // 准备测试另一用户商品所有者编号：9_800_000_000_000_002L 这一固定数值。
    private static final long OTHER_OWNER_ID = 9_800_000_000_000_002L;
    // 准备测试员工编号：9_800_000_000_000_003L 这一固定数值。
    private static final long OPERATOR_ID = 9_800_000_000_000_003L;
    // 准备测试分类编号：9_800_000_000_000_010L 这一固定数值。
    private static final long CATEGORY_ID = 9_800_000_000_000_010L;
    // 准备测试规格属性编号：9_800_000_000_000_011L 这一固定数值。
    private static final long ATTRIBUTE_ID = 9_800_000_000_000_011L;
    // 准备测试商品编号：9_800_000_000_000_020L 这一固定数值。
    private static final long PRODUCT_ID = 9_800_000_000_000_020L;
    // 准备测试下架销售商品编号：9_800_000_000_000_021L 这一固定数值。
    private static final long OFF_SALE_PRODUCT_ID = 9_800_000_000_000_021L;
    // 准备SKU_VALID_ID：9_800_000_000_000_030L 这一固定数值。
    private static final long SKU_VALID_ID = 9_800_000_000_000_030L;
    // 准备测试规格禁用编号：9_800_000_000_000_031L 这一固定数值。
    private static final long SKU_DISABLED_ID = 9_800_000_000_000_031L;
    // 准备测试规格无库存编号：9_800_000_000_000_032L 这一固定数值。
    private static final long SKU_OUT_OF_STOCK_ID = 9_800_000_000_000_032L;
    // 准备测试规格限量编号：9_800_000_000_000_033L 这一固定数值。
    private static final long SKU_LIMITED_ID = 9_800_000_000_000_033L;
    // 准备测试规格下架销售编号：9_800_000_000_000_034L 这一固定数值。
    private static final long SKU_OFF_SALE_ID = 9_800_000_000_000_034L;
    // 准备FILE_ID：9_800_000_000_000_040L 这一固定数值。
    private static final long FILE_ID = 9_800_000_000_000_040L;
    // 准备MEDIA_ID：9_800_000_000_000_041L 这一固定数值。
    private static final long MEDIA_ID = 9_800_000_000_000_041L;
    // 准备测试仓库编号：9_800_000_000_000_050L 这一固定数值。
    private static final long WAREHOUSE_ID = 9_800_000_000_000_050L;
    // 准备测试购物车编号：9_800_000_000_000_060L 这一固定数值。
    private static final long CART_ID = 9_800_000_000_000_060L;
    // 准备CUSTOMER_ROLE_ID：1L 这一固定数值。
    private static final long CUSTOMER_ROLE_ID = 1L;
    // 准备PRODUCT_OPERATOR_ROLE_ID：3L 这一固定数值。
    private static final long PRODUCT_OPERATOR_ROLE_ID = 3L;
    // 准备仅用于该测试的固定加密字节配置：把测试字节转成 Base64 文本用于组装固定测试密钥所得结果。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 准备仅用于该测试的固定摘要字节配置：把测试字节转成 Base64 文本用于组装固定测试密钥所得结果。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    // 由测试容器扩展管理该依赖的生命周期。
    @Container
    // 创建集成测试使用的 MySQL 容器：集成测试专用 MySQL 依赖容器及连接参数。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 在当前参数位置传入当前测试声明的固定版本依赖镜像。
            DockerImageName.parse("mysql:8.0.36"))
            // 指定该集成测试独立使用的数据库名称。
            .withDatabaseName("smart_mall_cart_it")
            // 配置本测试专用数据库连接账号，供容器和应用测试连接使用。
            .withUsername("smart_mall_test")
            // 配置本测试专用数据库连接账号，供容器和应用测试连接使用。
            .withPassword("smart_mall_test_password")
            // 为测试数据库声明所需的启动参数。
            .withCommand("--log-bin-trust-function-creators=1");

    // 由测试容器扩展管理该依赖的生命周期。
    @Container
    // 创建集成测试使用的 Redis 容器：集成测试所需的外部依赖容器。
    private static final GenericContainer<?> REDIS = new GenericContainer<>(
            // 在当前参数位置传入当前测试声明的固定版本依赖镜像。
            DockerImageName.parse("redis:7.2.14-alpine"))
            // 声明测试容器内部需要映射的服务端口。
            .withExposedPorts(6379);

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
        registry.add("spring.data.redis.host", REDIS::getHost);
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("spring.data.redis.password", () -> "");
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

    // 由 Spring 测试容器注入真实组件或模拟 HTTP 入口。
    @Autowired
    // 声明Redis 字符串操作入口。
    private StringRedisTemplate redisTemplate;

    // 由 Spring 测试容器注入真实组件或模拟 HTTP 入口。
    @Autowired
    // 声明JSON 序列化与反序列化工具。
    private ObjectMapper objectMapper;

    // 由 Spring 测试容器注入真实组件或模拟 HTTP 入口。
    @Autowired
    // 声明购物车读写服务。
    private CartService cartService;

    // 在每个测试前重新准备身份依赖或数据库样本。
    @BeforeEach
    // 调用原有样本清理和重建逻辑，让每个集成场景从确定数据开始。
    void resetState() {
        // 在当前参数位置传入清理测试账号的权限缓存以控制待验证的权限读取边界所得结果。
        clearRbacCache();
        // 在当前参数位置传入清理本测试创建的数据，避免后续场景受到已有记录影响所得结果。
        deleteTestData();
        // 在当前参数位置传入创建测试用户及其所需的角色关联所得结果。
        createUser(OWNER_ID, "cart_owner", CUSTOMER_ROLE_ID);
        // 在当前参数位置传入创建测试用户及其所需的角色关联所得结果。
        createUser(OTHER_OWNER_ID, "cart_other", CUSTOMER_ROLE_ID);
        // 在当前参数位置传入创建测试用户及其所需的角色关联所得结果。
        createUser(OPERATOR_ID, "cart_operator", PRODUCT_OPERATOR_ROLE_ID);
        // 在当前参数位置传入插入购物车测试所需的可售与失效商品规格样本所得结果。
        insertCatalogFixtures();
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证购物车接口要求已认证顾客及购物车管理权限。
    void cartEndpointsRequireAuthenticationAndCustomerCartPermission() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/cart"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isUnauthorized())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post("/api/v1/cart/items")
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(addRequest(SKU_VALID_ID, 1)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isUnauthorized())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/cart")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(operator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(patch("/api/v1/cart/items/{skuId}", SKU_VALID_ID)
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content("{\"quantity\":2}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isUnauthorized())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 按凭证删除已消费的结算预览快照。
        mockMvc.perform(delete("/api/v1/cart/items/{skuId}", SKU_VALID_ID)
                        // 为本次测试请求附加身份或请求处理器。
                        .with(operator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证读取空购物车不额外创建数据库记录。
    void emptyCartReadDoesNotCreateDatabaseRows() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/cart")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(customer(OWNER_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items.length()").value(0))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.lineCount").value(0))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.totalQuantity").value(0))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("0.00"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.hasInvalidSelectedItems").value(false));

        // 断言查询指定测试表或条件下的记录数量供断言所得结果符合本场景期望，确保前述处理没有改变未授权数据。
        assertThat(count("SELECT COUNT(*) FROM mall_cart WHERE user_id = ?", OWNER_ID)).isZero();
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证只在当前用户购物车加入或合并可售规格。
    void addsAndMergesSellableSkuOnlyInCurrentUsersCart() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(header().string(HttpHeaders.LOCATION,
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "/api/v1/cart/items/" + SKU_VALID_ID))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].skuId").value(Long.toString(SKU_VALID_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].quantity").value(2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].currentPrice").value("89.90"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].availableQuantity").value(120))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].validity").value("VALID"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].specs.Color").value("Black"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].cover").value(
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "/api/v1/files/" + FILE_ID + "/content"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 3))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items.length()").value(1))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].quantity").value(5))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.totalQuantity").value(5))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("449.50"));

        // 断言查询指定测试表或条件下的记录数量供断言所得结果符合本场景期望，确保前述处理没有改变未授权数据。
        assertThat(count("SELECT COUNT(*) FROM mall_cart WHERE user_id = ?", OWNER_ID)).isEqualTo(1);
        // 断言查询指定测试表或条件下的记录数量供断言所得结果符合本场景期望，确保前述处理没有改变未授权数据。
        // SQL 查询：购物车商品表、购物车主表；问号参数由调用处按顺序绑定。
        assertThat(count("""
                SELECT COUNT(*) FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ?
                """, OWNER_ID, SKU_VALID_ID)).isEqualTo(1);

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/cart")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(customer(OTHER_OWNER_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证非法数量、不可售规格及不存在规格均不能加入购物车。
    void addRejectsInvalidQuantityUnavailableSkuAndMissingSku() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 0))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(postItem(OWNER_ID, 9_899_999_999_999_999L, 1))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isNotFound())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 逐个用禁用缺货或下架规格提交请求，验证这些状态都不能加入购物车。
        for (long skuId : List.of(
                // 按调用顺序传入测试规格禁用编号、测试规格无库存编号、测试规格下架销售编号。
                SKU_DISABLED_ID, SKU_OUT_OF_STOCK_ID, SKU_OFF_SALE_ID)) {
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(postItem(OWNER_ID, skuId, 1))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isConflict())
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(jsonPath("$.code").value("ERR-006"));
        }

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(postItem(OWNER_ID, SKU_LIMITED_ID, 6))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isConflict())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言查询指定测试表或条件下的记录数量供断言所得结果符合本场景期望，确保前述处理没有改变未授权数据。
        assertThat(count("SELECT COUNT(*) FROM mall_cart WHERE user_id = ?", OWNER_ID)).isZero();
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证同规格累加数量仍受每条目上限限制。
    void addEnforcesCombinedQuantityLimit() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 99))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 1))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isUnprocessableEntity())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：购物车商品表、购物车主表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT ci.quantity FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ?
                """, Integer.class, OWNER_ID, SKU_VALID_ID)).isEqualTo(99);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证并发加入购物车仅创建一个有效购物车并合并同规格条目。
    void concurrentAddsCreateOneActiveCartAndMergeOneSkuLine() throws Exception {
        // 创建准备门闩，等待所有并发请求到达测试边界。
        CountDownLatch ready = new CountDownLatch(2);
        // 创建起跑门闩，用于同时放行已经准备好的并发请求。
        CountDownLatch start = new CountDownLatch(1);
        // 准备executor：创建固定线程数的测试线程池用于并发请求所得结果。
        ExecutorService executor = Executors.newFixedThreadPool(2);
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try {
            // 准备第一个请求返回的结果：提交到并发测试线程池的请求任务。
            Future<?> first = executor.submit(() -> addAfterBarrier(ready, start));
            // 准备第二个请求返回的结果：提交到并发测试线程池的请求任务。
            Future<?> second = executor.submit(() -> addAfterBarrier(ready, start));
            // 断言由预览是否可用于下单组成的当前调用数据符合本场景期望。
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            // 让当前请求到达同步边界，通知或放行其他并发请求。
            start.countDown();
            // 在当前参数位置传入从第一个请求返回的结果按当前明细或编号读取的值。
            first.get(10, TimeUnit.SECONDS);
            // 在当前参数位置传入从第二个请求返回的结果按当前明细或编号读取的值。
            second.get(10, TimeUnit.SECONDS);
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        } finally {
            // 按原有测试逻辑停止线程池，避免测试线程残留。
            executor.shutdownNow();
        }

        // 断言查询指定测试表或条件下的记录数量供断言所得结果符合本场景期望，确保前述处理没有改变未授权数据。
        assertThat(count("SELECT COUNT(*) FROM mall_cart WHERE user_id = ?", OWNER_ID)).isEqualTo(1);
        // 断言查询指定测试表或条件下的记录数量供断言所得结果符合本场景期望，确保前述处理没有改变未授权数据。
        // SQL 查询：购物车商品表、购物车主表；问号参数由调用处按顺序绑定。
        assertThat(count("""
                SELECT COUNT(*) FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ? AND ci.quantity = 2
                """, OWNER_ID, SKU_VALID_ID)).isEqualTo(1);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证读取购物车时重新核验价格库存和各类失效原因。
    void readRevalidatesPriceStockAndEachInvalidReason() throws Exception {
        // 在当前参数位置传入插入覆盖不同失效原因与勾选状态的购物车条目所得结果。
        insertCartWithAllStates();
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("UPDATE mall_sku SET sale_price = 79.50 WHERE id = ?", SKU_VALID_ID);

        // 准备本次处理结果：由模拟 HTTP 测试入口、当前用户的有效购物车组成的当前调用数据。
        MvcResult result = mockMvc.perform(get("/api/v1/cart")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(customer(OWNER_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.lineCount").value(5))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.totalQuantity").value(11))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("159.00"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.hasInvalidSelectedItems").value(true))
                // 取得模拟 HTTP 调用的执行结果以继续验证。
                .andReturn();

        // 准备商品明细集合：把规格 JSON 解析为便于遍历的节点树所得结果。
        JsonNode items = objectMapper.readTree(result.getResponse().getContentAsByteArray())
                // 从测试 JSON 响应读取声明的字段节点。
                .path("data").path("items");
        // 在当前参数位置传入逐项断言购物车商品数量有效性和展示字段所得结果。
        assertLine(items, SKU_VALID_ID, "VALID", "79.50", 120);
        // 在当前参数位置传入逐项断言购物车商品数量有效性和展示字段所得结果。
        assertLine(items, SKU_LIMITED_ID, "INSUFFICIENT_STOCK", "49.00", 5);
        // 在当前参数位置传入逐项断言购物车商品数量有效性和展示字段所得结果。
        assertLine(items, SKU_DISABLED_ID, "SKU_DISABLED", "39.00", 10);
        // 在当前参数位置传入逐项断言购物车商品数量有效性和展示字段所得结果。
        assertLine(items, SKU_OUT_OF_STOCK_ID, "OUT_OF_STOCK", "29.00", 0);
        // 在当前参数位置传入逐项断言购物车商品数量有效性和展示字段所得结果。
        assertLine(items, SKU_OFF_SALE_ID, "PRODUCT_OFF_SALE", "19.00", 10);
        // 断言读取模拟 HTTP 执行响应所得结果符合本场景期望。
        assertThat(result.getResponse().getContentAsString())
                // 断言响应不含原始收件姓名或完整手机号，核验脱敏效果。
                .doesNotContain("smart-mall-cart-it", "private/cart/");
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证修改数量和勾选后由服务端重算汇总信息。
    void updatesQuantityAndSelectionWithServerRecalculatedSummary() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID,
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "{\"quantity\":3,\"selected\":false}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].quantity").value(3))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].selected").value(false))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.totalQuantity").value(3))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.selectedQuantity").value(0))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("0.00"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID,
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "{\"selected\":true,\"selectedAmount\":\"0.01\"}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-002"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID, "{\"selected\":true}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].selected").value(true))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.selectedQuantity").value(3))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("269.70"));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证修改购物车时拒绝非法参数、不可售状态和其他用户条目。
    void updateRejectsInvalidPayloadUnavailableStateAndForeignOwnership() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID, "{}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID, "{\"quantity\":0}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(patchItem(OTHER_OWNER_ID, SKU_VALID_ID, "{\"quantity\":1}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isNotFound())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 更新：库存余额表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                UPDATE mall_inventory
                SET reserved_qty = 119
                WHERE warehouse_id = ? AND sku_id = ?
                """, WAREHOUSE_ID, SKU_VALID_ID);
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(patchItem(OWNER_ID, SKU_VALID_ID, "{\"quantity\":2}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isConflict())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：购物车商品表、购物车主表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT ci.quantity FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ?
                """, Integer.class, OWNER_ID, SKU_VALID_ID)).isEqualTo(2);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证失效条目保留到用户主动删除且不能再次勾选。
    void invalidLinesRemainUntilExplicitlyDeletedAndCannotBeSelected() throws Exception {
        // 在当前参数位置传入插入覆盖不同失效原因与勾选状态的购物车条目所得结果。
        insertCartWithAllStates();

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(patchItem(OWNER_ID, SKU_DISABLED_ID, "{\"selected\":false}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.lineCount").value(5))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.hasInvalidSelectedItems").value(true));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(patchItem(OWNER_ID, SKU_DISABLED_ID, "{\"selected\":true}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isConflict())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(patchItem(OWNER_ID, SKU_DISABLED_ID, "{\"quantity\":2}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isConflict())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言查询指定测试表或条件下的记录数量供断言所得结果符合本场景期望，确保前述处理没有改变未授权数据。
        // SQL 查询：购物车商品表、购物车主表；问号参数由调用处按顺序绑定。
        assertThat(count("""
                SELECT COUNT(*) FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ? AND ci.selected = 0
                """, OWNER_ID, SKU_DISABLED_ID)).isEqualTo(1);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证只删除本人条目并返回重新计算的购物车。
    void deletesOnlyCurrentUsersLineAndReturnsRecalculatedCart() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(postItem(OWNER_ID, SKU_VALID_ID, 2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated());

        // 删除指定购物车商品条目。
        mockMvc.perform(deleteItem(OTHER_OWNER_ID, SKU_VALID_ID))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isNotFound())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 删除指定购物车商品条目。
        mockMvc.perform(deleteItem(OWNER_ID, SKU_VALID_ID))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items.length()").value(0))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.lineCount").value(0))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.summary.selectedAmount").value("0.00"));

        // 删除指定购物车商品条目。
        mockMvc.perform(deleteItem(OWNER_ID, SKU_VALID_ID))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isNotFound())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 断言查询指定测试表或条件下的记录数量供断言所得结果符合本场景期望，确保前述处理没有改变未授权数据。
        // SQL 查询：购物车商品表、购物车主表；问号参数由调用处按顺序绑定。
        assertThat(count("""
                SELECT COUNT(*) FROM mall_cart_item ci
                JOIN mall_cart c ON c.id = ci.cart_id
                WHERE c.user_id = ? AND ci.sku_id = ?
                """, OWNER_ID, SKU_VALID_ID)).isZero();
    }

    // 插入购物车测试所需的可售与失效商品规格样本。
    private void insertCatalogFixtures() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：商品分类表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_CART_CATEGORY', 'Cart category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：mall_attribute；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, status)
                VALUES (?, 'TEST_CART_COLOR', 'Color', 'TEXT', 'ENABLED')
                """, ATTRIBUTE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：商品表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES
                  (?, 'TEST-CART-ON', ?, 'Current cart product', 'ON_SALE', ?, ?),
                  (?, 'TEST-CART-OFF', ?, 'Off-sale cart product', 'OFF_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID,
                // 按调用顺序传入测试下架销售商品编号、测试分类编号、测试商品所有者编号、测试商品所有者编号。
                OFF_SALE_PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：规格商品表；问号参数由调用处按顺序绑定。
        // 在数据库内限制返回条数或分页范围。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order)
                VALUES
                  (?, ?, 'TEST-CART-VALID', JSON_OBJECT('Color', 'Black'),
                   UNHEX(SHA2('cart-valid', 256)), 89.90, 'ENABLED', 10),
                  (?, ?, 'TEST-CART-DISABLED', JSON_OBJECT('Color', 'Gray'),
                   UNHEX(SHA2('cart-disabled', 256)), 39.00, 'DISABLED', 20),
                  (?, ?, 'TEST-CART-OUT', JSON_OBJECT('Color', 'White'),
                   UNHEX(SHA2('cart-out', 256)), 29.00, 'ENABLED', 30),
                  (?, ?, 'TEST-CART-LIMITED', JSON_OBJECT('Color', 'Blue'),
                   UNHEX(SHA2('cart-limited', 256)), 49.00, 'ENABLED', 40),
                  (?, ?, 'TEST-CART-OFF-SALE', JSON_OBJECT('Color', 'Red'),
                   UNHEX(SHA2('cart-off-sale', 256)), 19.00, 'ENABLED', 10)
                """, SKU_VALID_ID, PRODUCT_ID,
                // 按调用顺序传入测试规格禁用编号、测试商品编号。
                SKU_DISABLED_ID, PRODUCT_ID,
                // 按调用顺序传入测试规格无库存编号、测试商品编号。
                SKU_OUT_OF_STOCK_ID, PRODUCT_ID,
                // 按调用顺序传入测试规格限量编号、测试商品编号。
                SKU_LIMITED_ID, PRODUCT_ID,
                // 按调用顺序传入测试规格下架销售编号、测试下架销售商品编号。
                SKU_OFF_SALE_ID, OFF_SALE_PRODUCT_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：mall_sku_spec；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_sku_spec
                  (sku_id, attribute_id, value_text, sort_order)
                VALUES
                  (?, ?, 'Black', 10),
                  (?, ?, 'Gray', 10),
                  (?, ?, 'White', 10),
                  (?, ?, 'Blue', 10),
                  (?, ?, 'Red', 10)
                """, SKU_VALID_ID, ATTRIBUTE_ID,
                // 按调用顺序传入测试规格禁用编号、测试规格属性编号。
                SKU_DISABLED_ID, ATTRIBUTE_ID,
                // 按调用顺序传入测试规格无库存编号、测试规格属性编号。
                SKU_OUT_OF_STOCK_ID, ATTRIBUTE_ID,
                // 按调用顺序传入测试规格限量编号、测试规格属性编号。
                SKU_LIMITED_ID, ATTRIBUTE_ID,
                // 按调用顺序传入测试规格下架销售编号、测试规格属性编号。
                SKU_OFF_SALE_ID, ATTRIBUTE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：文件对象表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-cart-it', 'private/cart/cover.jpg', 'cover.jpg',
                        'image/jpeg', 128, UNHEX(SHA2('cart-cover', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, FILE_ID, OWNER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：商品媒体关联表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order)
                VALUES (?, ?, ?, 'IMAGE', 1, 10)
                """, MEDIA_ID, PRODUCT_ID, FILE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：仓库表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse
                  (id, warehouse_code, name, status)
                VALUES (?, 'TEST_CART_WH', 'Cart warehouse', 'ENABLED')
                """, WAREHOUSE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：库存余额表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty)
                VALUES
                  (?, ?, ?, 120, 0),
                  (?, ?, ?, 10, 0),
                  (?, ?, ?, 0, 0),
                  (?, ?, ?, 5, 0),
                  (?, ?, ?, 10, 0)
                """, 9_800_000_000_000_070L, WAREHOUSE_ID, SKU_VALID_ID,
                // 按调用顺序传入9_800_000_000_000_071L 这一固定数值、测试仓库编号、测试规格禁用编号。
                9_800_000_000_000_071L, WAREHOUSE_ID, SKU_DISABLED_ID,
                // 按调用顺序传入9_800_000_000_000_072L 这一固定数值、测试仓库编号、测试规格无库存编号。
                9_800_000_000_000_072L, WAREHOUSE_ID, SKU_OUT_OF_STOCK_ID,
                // 按调用顺序传入9_800_000_000_000_073L 这一固定数值、测试仓库编号、测试规格限量编号。
                9_800_000_000_000_073L, WAREHOUSE_ID, SKU_LIMITED_ID,
                // 按调用顺序传入9_800_000_000_000_074L 这一固定数值、测试仓库编号、测试规格下架销售编号。
                9_800_000_000_000_074L, WAREHOUSE_ID, SKU_OFF_SALE_ID);
    }

    // 插入覆盖不同失效原因与勾选状态的购物车条目。
    private void insertCartWithAllStates() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：购物车主表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_cart (id, user_id, status)
                VALUES (?, ?, 'ACTIVE')
                """, CART_ID, OWNER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：购物车商品表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_cart_item
                  (id, cart_id, sku_id, quantity, selected)
                VALUES
                  (?, ?, ?, 2, 1),
                  (?, ?, ?, 1, 1),
                  (?, ?, ?, 1, 1),
                  (?, ?, ?, 6, 1),
                  (?, ?, ?, 1, 1)
                """, 9_800_000_000_000_080L, CART_ID, SKU_VALID_ID,
                // 按调用顺序传入9_800_000_000_000_081L 这一固定数值、测试购物车编号、测试规格禁用编号。
                9_800_000_000_000_081L, CART_ID, SKU_DISABLED_ID,
                // 按调用顺序传入9_800_000_000_000_082L 这一固定数值、测试购物车编号、测试规格无库存编号。
                9_800_000_000_000_082L, CART_ID, SKU_OUT_OF_STOCK_ID,
                // 按调用顺序传入9_800_000_000_000_083L 这一固定数值、测试购物车编号、测试规格限量编号。
                9_800_000_000_000_083L, CART_ID, SKU_LIMITED_ID,
                // 按调用顺序传入9_800_000_000_000_084L 这一固定数值、测试购物车编号、测试规格下架销售编号。
                9_800_000_000_000_084L, CART_ID, SKU_OFF_SALE_ID);
    }

    // 逐项断言购物车商品数量有效性和展示字段。
    private void assertLine(
            // 声明商品明细集合。
            JsonNode items,
            // 声明规格商品编号。
            long skuId,
            // 声明购物车商品失效原因。
            String validity,
            // 接收 price，作为当前调用或记录的数据。
            String price,
            // 声明可用库存数量。
            long availableQuantity) {
        // 准备当前商品明细：从购物车响应中找到指定规格的商品行供断言所得结果。
        JsonNode line = findLine(items, skuId);
        // 断言从测试 JSON 响应读取声明的字段节点所得结果符合本场景期望。
        assertThat(line.path("validity").asText()).isEqualTo(validity);
        // 断言从测试 JSON 响应读取声明的字段节点所得结果符合本场景期望。
        assertThat(line.path("valid").asBoolean()).isEqualTo("VALID".equals(validity));
        // 断言从测试 JSON 响应读取声明的字段节点所得结果符合本场景期望。
        assertThat(line.path("currentPrice").asText()).isEqualTo(price);
        // 断言从测试 JSON 响应读取声明的字段节点所得结果符合本场景期望。
        assertThat(line.path("availableQuantity").asLong()).isEqualTo(availableQuantity);
    }

    // 从购物车响应中找到指定规格的商品行供断言。
    private JsonNode findLine(JsonNode items, long skuId) {
        // 逐项处理商品明细集合，每次取出一个当前商品明细。
        for (JsonNode item : items) {
            // 当指定测试账号或仓库编号的十进制文本时处理此分支。
            if (Long.toString(skuId).equals(item.path("skuId").asText())) {
                // 返回当前商品明细。
                return item;
            }
        }
        // 以“测试断言失败异常，表示并发步骤未按预期完成”终止当前流程，保留对应业务错误语义。
        throw new AssertionError("Missing cart line for SKU " + skuId);
    }

    // 通过模拟 HTTP 入口提交加入购物车请求。
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postItem(
            // 声明用户编号。
            long userId,
            // 声明规格商品编号。
            long skuId,
            // 声明本行商品数量。
            int quantity) {
        // 返回执行测试 POST 请求并返回响应供断言所得结果。
        return post("/api/v1/cart/items")
                // 为本次测试请求附加身份或请求处理器。
                .with(customer(userId))
                // 指定本次请求正文按 JSON 类型处理。
                .contentType(MediaType.APPLICATION_JSON)
                // 设置本次请求 JSON 载荷。
                .content(addRequest(skuId, quantity));
    }

    // 通过模拟 HTTP 入口修改购物车数量或勾选状态。
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder patchItem(
            // 声明用户编号。
            long userId,
            // 声明规格商品编号。
            long skuId,
            // 接收 requestBody，作为当前调用或记录的数据。
            String requestBody) {
        // 返回执行测试 PATCH 请求并返回响应供断言所得结果。
        return patch("/api/v1/cart/items/{skuId}", skuId)
                // 为本次测试请求附加身份或请求处理器。
                .with(customer(userId))
                // 指定本次请求正文按 JSON 类型处理。
                .contentType(MediaType.APPLICATION_JSON)
                // 设置本次请求 JSON 载荷。
                .content(requestBody);
    }

    // 通过模拟 HTTP 入口删除购物车指定商品。
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder deleteItem(
            // 声明用户编号。
            long userId,
            // 声明规格商品编号。
            long skuId) {
        // 返回按凭证删除已消费的结算预览快照所得结果。
        return delete("/api/v1/cart/items/{skuId}", skuId)
                // 为本次测试请求附加身份或请求处理器。
                .with(customer(userId));
    }

    // 构造加入购物车所需的规格编号与数量载荷。
    private String addRequest(long skuId, int quantity) {
        // 返回当前分支使用的固定文案或载荷片段加规格商品编号加当前分支使用的固定文案或载荷片段加本行商品数量加固定文本“}”。
        return "{\"skuId\":" + skuId + ",\"quantity\":" + quantity + "}";
    }

    // 为模拟 HTTP 请求设置顾客身份与声明权限。
    private org.springframework.test.web.servlet.request.RequestPostProcessor customer(long userId) {
        // 返回验证jwt所得结果。
        return jwt()
                // 将测试身份的用户编号放入令牌 subject 声明。
                .jwt(token -> token.subject(Long.toUnsignedString(userId)))
                // 为测试令牌声明角色和权限；是否可操作仍由服务实时数据库复验决定。
                .authorities(
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("cart:manage-own"));
    }

    // 为模拟 HTTP 请求设置非顾客操作身份。
    private org.springframework.test.web.servlet.request.RequestPostProcessor operator() {
        // 返回验证jwt所得结果。
        return jwt()
                // 将测试身份的用户编号放入令牌 subject 声明。
                .jwt(token -> token.subject(Long.toUnsignedString(OPERATOR_ID)))
                // 为测试令牌声明角色和权限；是否可操作仍由服务实时数据库复验决定。
                .authorities(
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("ROLE_PRODUCT_OPERATOR"),
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("catalog:manage"));
    }

    // 等待并发屏障后同时加入购物车，以验证竞争下的数据合并。
    private void addAfterBarrier(CountDownLatch ready, CountDownLatch start) {
        // 准备jwt：创建供当前集成测试使用的模拟 JWT 令牌所得结果。
        var jwt = Jwt.withTokenValue("synthetic-cart-owner")
                // 附加幂等重放标记或本次请求需要的 HTTP 头。
                .header("alg", "none")
                // 将测试身份的用户编号放入令牌 subject 声明。
                .subject(Long.toUnsignedString(OWNER_ID))
                // 校验仓库授权并认领订单预占分组，建立拣货发货单。
                .claim("roles", List.of("CUSTOMER"))
                // 完成当前测试令牌请求或业务对象的构造。
                .build();
        // 为当前测试线程设置登录主体，模拟业务认证上下文。
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                // 按调用顺序传入jwt、构造当前测试声明的值或参数组合所得结果。
                jwt, List.of(
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("cart:manage-own"))));
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try {
            // 让当前请求到达同步边界，通知或放行其他并发请求。
            ready.countDown();
            // 当不满足“由当前规格批次起始位置组成的当前调用数据”时处理此分支。
            if (!start.await(5, TimeUnit.SECONDS)) {
                // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
                throw new IllegalStateException("Concurrent cart test did not start in time.");
            }
            // 向购物车读写服务收集按声明顺序提供的测试商品所有者编号、SKU_VALID_ID、1 这一固定数值。
            cartService.add(OWNER_ID, SKU_VALID_ID, 1);
        // 捕获 InterruptedException exception，按该业务入口的失败语义处理。
        } catch (InterruptedException exception) {
            // 恢复测试线程的中断标记。
            Thread.currentThread().interrupt();
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Concurrent cart test was interrupted.", exception);
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        } finally {
            // 按测试原有逻辑清理线程认证上下文。
            SecurityContextHolder.clearContext();
        }
    }

    // 创建测试用户及其所需的角色关联。
    private void createUser(long userId, String username, long roleId) {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, '$2a$12$test-only-unused-hash', ?, 'ACTIVE')
                """, userId, username, username);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户角色关联表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, ?, NULL)
                """, userId, roleId);
    }

    // 查询指定测试表或条件下的记录数量供断言。
    private int count(String sql, Object... arguments) {
        // 准备统计得到的记录数：参数化 SQL 返回的单值查询结果。
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, arguments);
        // 数据库计数为空时按零处理，否则使用实际统计总数。
        return count == null ? 0 : count;
    }

    // 清理测试账号的权限缓存以控制待验证的权限读取边界。
    private void clearRbacCache() {
        // 准备keys：查询测试账号的权限缓存键以执行原有隔离清理所得结果。
        Set<String> keys = redisTemplate.keys("smart-mall:rbac:*");
        // 当keys不等于空值，且不满足“当前集合或可选结果为空的判断”时处理此分支。
        if (keys != null && !keys.isEmpty()) {
            // 按凭证删除已消费的结算预览快照。
            redisTemplate.delete(keys);
        }
    }

    // 清理本测试创建的数据，避免后续场景受到已有记录影响。
    private void deleteTestData() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_cart_item WHERE cart_id = ?", CART_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_cart WHERE user_id IN (?, ?)", OWNER_ID, OTHER_OWNER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE warehouse_id = ?", WAREHOUSE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id = ?", WAREHOUSE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = ?", MEDIA_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 删除：mall_sku_spec；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                DELETE FROM mall_sku_spec
                WHERE sku_id IN (?, ?, ?, ?, ?)
                """, SKU_VALID_ID, SKU_DISABLED_ID, SKU_OUT_OF_STOCK_ID,
                // 按调用顺序传入测试规格限量编号、测试规格下架销售编号。
                SKU_LIMITED_ID, SKU_OFF_SALE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 删除：规格商品表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                DELETE FROM mall_sku
                WHERE id IN (?, ?, ?, ?, ?)
                """, SKU_VALID_ID, SKU_DISABLED_ID, SKU_OUT_OF_STOCK_ID,
                // 按调用顺序传入测试规格限量编号、测试规格下架销售编号。
                SKU_LIMITED_ID, SKU_OFF_SALE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id IN (?, ?)",
                // 按调用顺序传入测试商品编号、测试下架销售商品编号。
                PRODUCT_ID, OFF_SALE_PRODUCT_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE id = ?", ATTRIBUTE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        // 逐项处理构造当前测试声明的值或参数组合所得结果，每次取出一个用户编号。
        for (long userId : List.of(OWNER_ID, OTHER_OWNER_ID, OPERATOR_ID)) {
            // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
            jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
            // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
            jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", userId);
        }
    }

    // 把测试字节转成 Base64 文本用于组装固定测试密钥。
    private static String base64(String value) {
        // 返回将字节编码为字符串供凭证或测试配置使用所得结果。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
