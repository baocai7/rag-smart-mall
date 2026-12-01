// 本文件属于履约模块的测试或模块根包。
package com.example.smartmall.fulfillment;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 jwt 构造测试请求的登录身份。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 使用 get 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 使用 post 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 使用 content 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
// 使用 jsonPath 驱动集成测试上下文与 HTTP 请求。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 status，用于当前状态。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 UserAddressService，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.auth.application.UserAddressService;
// 引入 JwtTestKeys，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.test.JwtTestKeys;
// 引入 ObjectMapper，用于将快照事件或测试载荷转换为 JSON 的工具。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 StandardCharsets，供本文件的业务数据访问或测试协作使用。
import java.nio.charset.StandardCharsets;
// 使用 Timestamp 读取数据库列或转换数据库时间。
import java.sql.Timestamp;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 Base64 保存集合可选结果或处理编码。
import java.util.Base64;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;
// 使用 Callable 控制并发测试与跨调用可见的状态。
import java.util.concurrent.Callable;
// 引入 CountDownLatch，用于并发测试同步门闩，协调各请求准备完成与同时开始。
import java.util.concurrent.CountDownLatch;
// 使用 ExecutorService 控制并发测试与跨调用可见的状态。
import java.util.concurrent.ExecutorService;
// 使用 Executors 控制并发测试与跨调用可见的状态。
import java.util.concurrent.Executors;
// 使用 Future 控制并发测试与跨调用可见的状态。
import java.util.concurrent.Future;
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
// 引入 MediaType，供本文件的业务数据访问或测试协作使用。
import org.springframework.http.MediaType;
// 引入 SimpleGrantedAuthority，用于赋给测试登录身份的一项角色或权限声明。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 使用 DirtiesContext 驱动集成测试上下文与 HTTP 请求。
import org.springframework.test.annotation.DirtiesContext;
// 使用 DynamicPropertyRegistry 驱动集成测试上下文与 HTTP 请求。
import org.springframework.test.context.DynamicPropertyRegistry;
// 使用 DynamicPropertySource 驱动集成测试上下文与 HTTP 请求。
import org.springframework.test.context.DynamicPropertySource;
// 使用 MockMvc 驱动集成测试上下文与 HTTP 请求。
import org.springframework.test.web.servlet.MockMvc;
// 引入 MySQLContainer，用于集成测试专用 MySQL 依赖容器及连接参数。
import org.testcontainers.containers.MySQLContainer;
// 引入 GenericContainer，用于集成测试所需的外部依赖容器。
import org.testcontainers.containers.GenericContainer;
// 使用 Container 配置集成测试的容器依赖。
import org.testcontainers.junit.jupiter.Container;
// 使用 Testcontainers 配置集成测试的容器依赖。
import org.testcontainers.junit.jupiter.Testcontainers;
// 使用 DockerImageName 配置集成测试的容器依赖。
import org.testcontainers.utility.DockerImageName;

// 启动测试应用上下文验证真实组件协作。
@SpringBootTest(properties = {"smart-mall.rag.recovery.enabled=false",
        // 传入本分支使用的固定文本说明或测试载荷片段。
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        // 传入本分支使用的固定文本说明或测试载荷片段。
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=1"})
// 注入模拟 HTTP 调用入口以验证接口行为。
@AutoConfigureMockMvc
// 启用容器依赖支持，并按声明决定缺少 Docker 时的行为。
@Testcontainers
// 按 DirtiesContext 声明本字段或方法的框架约束。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 验证 FulfillmentQueue 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class FulfillmentQueueIT {

    // 由 Spring 测试容器注入真实组件或模拟 HTTP 入口。
    @Autowired private javax.sql.DataSource faultDataSource;
    // 按 org 声明本字段或方法的框架约束。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    // 接收 faultRepository，作为当前调用或记录的数据。
    private com.example.smartmall.fulfillment.infrastructure.JdbcFulfillmentShipmentRepository faultRepository;

    // 按 org 声明本字段或方法的框架约束。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    // 接收 claimFaultRepository，作为当前调用或记录的数据。
    private com.example.smartmall.fulfillment.infrastructure.JdbcFulfillmentClaimRepository claimFaultRepository;

    // 按 org 声明本字段或方法的框架约束。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    // 接收 queueFaultRepository，作为当前调用或记录的数据。
    private com.example.smartmall.fulfillment.infrastructure.JdbcFulfillmentQueueRepository queueFaultRepository;

    // 由 Spring 测试容器注入真实组件或模拟 HTTP 入口。
    @Autowired private org.springframework.context.ApplicationContext tokenContext;
    // 声明集成测试使用的 Redis 容器，具体对象由下方构造表达式创建。
    @Container private static final GenericContainer<?> REDIS =
            // 在此参数位置构造集成测试所需的外部依赖容器。
            new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name -> false).withExposedPorts(6379);

    // 准备测试员工编号：9_829_100_000_000_001L 这一固定数值。
    private static final long OPERATOR_ID = 9_829_100_000_000_001L;
    // 准备VIEWER_ID：9_829_100_000_000_002L 这一固定数值。
    private static final long VIEWER_ID = 9_829_100_000_000_002L;
    // 准备测试管理员编号：9_829_100_000_000_003L 这一固定数值。
    private static final long ADMIN_ID = 9_829_100_000_000_003L;
    // 准备测试顾客编号：9_829_100_000_000_004L 这一固定数值。
    private static final long CUSTOMER_ID = 9_829_100_000_000_004L;
    // 准备测试分类编号：9_829_100_000_000_010L 这一固定数值。
    private static final long CATEGORY_ID = 9_829_100_000_000_010L;
    // 准备测试商品编号：9_829_100_000_000_011L 这一固定数值。
    private static final long PRODUCT_ID = 9_829_100_000_000_011L;
    // 准备测试规格一编号：9_829_100_000_000_012L 这一固定数值。
    private static final long SKU_ONE_ID = 9_829_100_000_000_012L;
    // 准备测试规格二编号：9_829_100_000_000_013L 这一固定数值。
    private static final long SKU_TWO_ID = 9_829_100_000_000_013L;
    // 准备测试仓库一编号：9_829_100_000_000_020L 这一固定数值。
    private static final long WAREHOUSE_ONE_ID = 9_829_100_000_000_020L;
    // 准备测试仓库二编号：9_829_100_000_000_021L 这一固定数值。
    private static final long WAREHOUSE_TWO_ID = 9_829_100_000_000_021L;
    // 准备测试库存一编号：9_829_100_000_000_022L 这一固定数值。
    private static final long INVENTORY_ONE_ID = 9_829_100_000_000_022L;
    // 准备测试库存二编号：9_829_100_000_000_023L 这一固定数值。
    private static final long INVENTORY_TWO_ID = 9_829_100_000_000_023L;
    // 准备测试订单一编号：9_829_100_000_000_030L 这一固定数值。
    private static final long ORDER_ONE_ID = 9_829_100_000_000_030L;
    // 准备测试订单二编号：9_829_100_000_000_031L 这一固定数值。
    private static final long ORDER_TWO_ID = 9_829_100_000_000_031L;
    // 准备测试订单三编号：9_829_100_000_000_032L 这一固定数值。
    private static final long ORDER_THREE_ID = 9_829_100_000_000_032L;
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
            .withDatabaseName("smart_mall_fulfillment_queue_it")
            // 配置本测试专用数据库连接账号，供容器和应用测试连接使用。
            .withUsername("smart_mall_test")
            // 配置本测试专用数据库连接账号，供容器和应用测试连接使用。
            .withPassword("smart_mall_test_password");

    // 把容器动态连接参数注册到测试应用配置。
    @DynamicPropertySource
    // 把测试容器地址与测试配置注册到 Spring 环境，不在此方法中执行业务请求。
    static void registerProperties(DynamicPropertyRegistry registry) {
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("spring.data.redis.host", REDIS::getHost);
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 向 Spring 测试环境注册当前配置键及其值来源，使应用连接本次测试依赖或采用测试策略。
        registry.add("spring.data.redis.password", () -> "");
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

    // 由 Spring 测试容器注入真实组件或模拟 HTTP 入口。
    @Autowired
    // 声明地址快照解密和脱敏服务。
    private UserAddressService userAddressService;

    // 由 Spring 测试容器注入真实组件或模拟 HTTP 入口。
    @Autowired
    // 声明JSON 序列化与反序列化工具。
    private ObjectMapper objectMapper;

    // 在每个测试前重新准备身份依赖或数据库样本。
    @BeforeEach
    // 调用原有样本清理和重建逻辑，让每个集成场景从确定数据开始。
    void resetState() {
        // 在当前参数位置传入按外键依赖顺序清理本测试写入的样本数据；这是原有测试清理方法所得结果。
        deleteFixtures();
        // 在当前参数位置传入写入该集成场景需要的用户权限仓库商品库存和订单样本所得结果。
        insertFixtures();
        // 逐项处理构造当前测试声明的值或参数组合所得结果，每次取出一个测试用户。
        for (long user:List.of(OPERATOR_ID,VIEWER_ID,ADMIN_ID,CUSTOMER_ID))
            // 使指定测试账号的授权缓存失效，让下一请求重新读取已提交的数据库权限。
            com.example.smartmall.test.TestAccessTokens.invalidateAuthorization(tokenContext,user);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证队列按实时仓库范围读取并在返回前拒绝已提交的权限撤销。
    void queueReadUsesCurrentScopeAndRejectsCommittedRevocationBeforeReturningRows() throws Exception {
        // 准备admin：为真实认证链路生成签名测试访问令牌所得结果。
        String admin=signedBearer(ADMIN_ID),staff=signedBearer(OPERATOR_ID);
        // 准备url：固定文本“/api/v1/admin/fulfillment/orders”。
        String url="/api/v1/admin/fulfillment/orders";
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get(url).header("Authorization",admin)).andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(4));
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR') WHERE user_id=?",ADMIN_ID);
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try {
            // 断言通过测试探针读取 RBAC 缓存中的角色集合符合本场景期望。
            assertThat(com.example.smartmall.test.FulfillmentAuthorizationProbe.roles(tokenContext,ADMIN_ID)).contains("PLATFORM_ADMIN");
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(get(url).header("Authorization",admin)).andExpect(status().isOk())
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(jsonPath("$.data.items.length()").value(0));
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        } finally {
            // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
            jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='PLATFORM_ADMIN') WHERE user_id=?",ADMIN_ID);
        }
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get(url).header("Authorization",staff)).andExpect(status().isOk());
        // 在真实组件调用边界注册测试回调，模拟提交撤权或依赖断开并观察事务结果。
        org.mockito.Mockito.doAnswer(invocation -> {
            // 准备本次处理结果：执行被监视真实组件的原始逻辑，再在指定边界注入测试变化所得结果。
            Object result=invocation.callRealMethod();
            // 在当前参数位置传入在独立已提交事务中撤销履约权限，模拟业务处理中发生的实时撤权所得结果。
            independentlyRevokeFulfillmentPermission();
            // 返回本次处理结果。
            return result;
        // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
        }).when(queueFaultRepository).findQueue(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try {
            // 准备接口响应数据：由模拟 HTTP 测试入口、当前订单仓库分组头组成的当前调用数据。
            String response=mockMvc.perform(get(url).header("Authorization",staff))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"))
                    // 取得模拟 HTTP 调用的执行结果以继续验证。
                    .andReturn().getResponse().getContentAsString();
            // 断言断言对外响应不包含底层驱动详情或未脱敏的用户信息所得结果符合本场景期望。
            assertThat(response).doesNotContain("FQ-ORDER","Queue item","recipient");
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        } finally {
            // 在当前参数位置传入恢复测试场景撤销的履约授权，以验证后续请求可以恢复所得结果。
            restoreFulfillmentPermission();
            // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
            org.mockito.Mockito.doCallRealMethod().when(queueFaultRepository).findQueue(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        }
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get(url).header("Authorization",staff)).andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(2));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证普通事件新增与既有重放都复验已提交的当前权限。
    void ordinaryEventWriteAndExistingReplayRecheckCommittedCurrentPermission() throws Exception {
        // 准备staff：为真实认证链路生成签名测试访问令牌所得结果。
        String staff=signedBearer(OPERATOR_ID);
        // 准备发货单数据：使用真实签名测试令牌提交认领请求所得结果。
        long shipment=signedClaim(ORDER_TWO_ID,WAREHOUSE_ONE_ID,staff);
        // 准备接口响应正文：构造物流事件的测试 JSON 载荷所得结果。
        String body=eventBody("PICKED",Instant.now(),"Current hub","Synthetic current event",true);
        // 在真实组件调用边界注册测试回调，模拟提交撤权或依赖断开并观察事务结果。
        org.mockito.Mockito.doAnswer(invocation -> {
            // 准备本次处理结果：执行被监视真实组件的原始逻辑，再在指定边界注入测试变化所得结果。
            Object result=invocation.callRealMethod();
            // 断言统计发货单物流事件条数，验证新增重放和回滚效果所得结果符合本场景期望。
            assertThat(eventCount(shipment)).isEqualTo(1);
            // 在当前参数位置传入在独立已提交事务中撤销履约权限，模拟业务处理中发生的实时撤权所得结果。
            independentlyRevokeFulfillmentPermission();
            // 返回本次处理结果。
            return result;
        // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
        }).when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try {
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post(eventUrl(shipment)).header("Authorization",staff).contentType(MediaType.APPLICATION_JSON).content(body))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"));
            // 断言统计发货单物流事件条数，验证新增重放和回滚效果所得结果符合本场景期望。
            assertThat(eventCount(shipment)).isZero();
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        } finally {
            // 在当前参数位置传入恢复测试场景撤销的履约授权，以验证后续请求可以恢复所得结果。
            restoreFulfillmentPermission();
            // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
            org.mockito.Mockito.doCallRealMethod().when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        }
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(eventUrl(shipment)).header("Authorization",staff).contentType(MediaType.APPLICATION_JSON).content(body))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated());
        // 在真实组件调用边界注册测试回调，模拟提交撤权或依赖断开并观察事务结果。
        org.mockito.Mockito.doAnswer(invocation -> {
            // 准备本次处理结果：执行被监视真实组件的原始逻辑，再在指定边界注入测试变化所得结果。
            Object result=invocation.callRealMethod();
            // 断言真实仓储查询仍存在匹配记录，使后续撤权验证基于已经发生的实际读取。
            assertThat(((java.util.Optional<?>)result).isPresent()).isTrue();
            // 在当前参数位置传入在独立已提交事务中撤销履约权限，模拟业务处理中发生的实时撤权所得结果。
            independentlyRevokeFulfillmentPermission();
            // 返回本次处理结果。
            return result;
        // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
        }).when(faultRepository).findDuplicateShipmentEvent(org.mockito.ArgumentMatchers.anyLong(),org.mockito.ArgumentMatchers.anyString(),
                // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
                org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyString(),
                // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
                org.mockito.ArgumentMatchers.anyBoolean(),org.mockito.ArgumentMatchers.anyString());
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try {
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post(eventUrl(shipment)).header("Authorization",staff).contentType(MediaType.APPLICATION_JSON).content(body))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isForbidden());
            // 断言统计发货单物流事件条数，验证新增重放和回滚效果所得结果符合本场景期望。
            assertThat(eventCount(shipment)).isEqualTo(1);
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        } finally {
            // 在当前参数位置传入恢复测试场景撤销的履约授权，以验证后续请求可以恢复所得结果。
            restoreFulfillmentPermission();
            // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
            org.mockito.Mockito.doCallRealMethod().when(faultRepository).findDuplicateShipmentEvent(org.mockito.ArgumentMatchers.anyLong(),org.mockito.ArgumentMatchers.anyString(),
                    // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
                    org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyString(),
                    // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
                    org.mockito.ArgumentMatchers.anyBoolean(),org.mockito.ArgumentMatchers.anyString());
        }
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(eventUrl(shipment)).header("Authorization",staff).contentType(MediaType.APPLICATION_JSON).content(body))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk());
        // 断言统计发货单物流事件条数，验证新增重放和回滚效果所得结果符合本场景期望。
        assertThat(eventCount(shipment)).isEqualTo(1);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证模拟物流保留管理员和履约授权要求而不要求订单读取权限。
    void mockLogisticsKeepsAdministratorAndFulfillmentGrantWithoutOrderReadRequirement() throws Exception {
        // 准备admin：为真实认证链路生成签名测试访问令牌所得结果。
        String admin=signedBearer(ADMIN_ID);
        // 准备发货单数据：使用真实签名测试令牌提交认领请求所得结果。
        long shipment=signedClaim(ORDER_THREE_ID,WAREHOUSE_TWO_ID,admin);
        // 准备接口响应正文：构造物流事件的测试 JSON 载荷所得结果。
        String body=eventBody("PICKED",Instant.now(),"Mock hub","Synthetic admin event",true);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("UPDATE sys_permission SET permission_code='synthetic:revoked-order-read' WHERE permission_code='order:read-authorized'");
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try {
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post(eventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isForbidden());
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post(mockEventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.data.source").value("MOCK_LOGISTICS"));
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post(mockEventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isOk());
            // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
            jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR') WHERE user_id=?",ADMIN_ID);
            // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
            try {
                // 断言通过测试探针读取 RBAC 缓存中的角色集合符合本场景期望。
                assertThat(com.example.smartmall.test.FulfillmentAuthorizationProbe.roles(tokenContext,ADMIN_ID)).contains("PLATFORM_ADMIN");
                // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
                mockMvc.perform(post(mockEventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                        // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                        .andExpect(status().isForbidden());
                // 断言统计发货单物流事件条数，验证新增重放和回滚效果所得结果符合本场景期望。
                assertThat(eventCount(shipment)).isEqualTo(1);
            // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
            } finally {
                // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
                jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='PLATFORM_ADMIN') WHERE user_id=?",ADMIN_ID);
            }
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        } finally {
            // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
            jdbcTemplate.update("UPDATE sys_permission SET permission_code='order:read-authorized' WHERE permission_code='synthetic:revoked-order-read'");
        }
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证模拟事件真实落库后权限被撤销时回滚写入。
    void mockEventInsertRollsBackWhenCurrentGrantIsRevokedAfterRealWrite() throws Exception {
        // 准备admin：为真实认证链路生成签名测试访问令牌所得结果。
        String admin=signedBearer(ADMIN_ID);
        // 准备发货单数据：使用真实签名测试令牌提交认领请求所得结果。
        long shipment=signedClaim(ORDER_THREE_ID,WAREHOUSE_TWO_ID,admin);
        // 准备接口响应正文：构造物流事件的测试 JSON 载荷所得结果。
        String body=eventBody("PICKED",Instant.now(),"Mock hub","Synthetic rollback event",true);
        // 在真实组件调用边界注册测试回调，模拟提交撤权或依赖断开并观察事务结果。
        org.mockito.Mockito.doAnswer(invocation -> {
            // 准备本次处理结果：执行被监视真实组件的原始逻辑，再在指定边界注入测试变化所得结果。
            Object result=invocation.callRealMethod();
            // 断言统计发货单物流事件条数，验证新增重放和回滚效果所得结果符合本场景期望。
            assertThat(eventCount(shipment)).isEqualTo(1);
            // 在当前参数位置传入在独立已提交事务中撤销履约权限，模拟业务处理中发生的实时撤权所得结果。
            independentlyRevokeFulfillmentPermission();
            // 返回本次处理结果。
            return result;
        // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
        }).when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try {
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post(mockEventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isForbidden());
            // 断言统计发货单物流事件条数，验证新增重放和回滚效果所得结果符合本场景期望。
            assertThat(eventCount(shipment)).isZero();
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        } finally {
            // 在当前参数位置传入恢复测试场景撤销的履约授权，以验证后续请求可以恢复所得结果。
            restoreFulfillmentPermission();
            // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
            org.mockito.Mockito.doCallRealMethod().when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        }
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(mockEventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated());
        // 断言统计发货单物流事件条数，验证新增重放和回滚效果所得结果符合本场景期望。
        assertThat(eventCount(shipment)).isEqualTo(1);
    }

    // 统计发货单物流事件条数，验证新增重放和回滚效果。
    private int eventCount(long shipment) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_shipment_event WHERE shipment_id=?",Integer.class,shipment);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证令牌已有缓存时数据库当前撤权仍阻止认领与发货。
    void warmJwtCurrentGrantRevocationBlocksBothClaimAndShip() throws Exception {
        // 准备staff：为真实认证链路生成签名测试访问令牌所得结果。
        String staff=signedBearer(OPERATOR_ID);
        // 准备发货单数据：使用真实签名测试令牌提交认领请求所得结果。
        long shipment=signedClaim(ORDER_ONE_ID,WAREHOUSE_ONE_ID,staff);
        // 断言通过测试探针读取 RBAC 缓存中的权限集合符合本场景期望。
        assertThat(com.example.smartmall.test.FulfillmentAuthorizationProbe.permissions(tokenContext,OPERATOR_ID))
                // 在当前参数位置传入由订单数据组成的当前调用数据。
                .contains("fulfillment:manage","order:read-authorized");
        // 逐项处理构造当前测试声明的值或参数组合所得结果，每次取出一个permission。
        for (String permission:List.of("fulfillment:manage","order:read-authorized")) {
            // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
            jdbcTemplate.update("UPDATE sys_permission SET permission_code=? WHERE permission_code=?",
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "synthetic:revoked-fulfillment",permission);
            // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
            try {
                // 在当前参数位置传入断言当前令牌提交认领与发货都被拒绝且业务事实未变化所得结果。
                rejectClaimAndShip(staff,shipment);
            // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
            } finally {
                // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
                jdbcTemplate.update("UPDATE sys_permission SET permission_code=? WHERE permission_code='synthetic:revoked-fulfillment'",permission);
            }
        }
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("UPDATE sys_user SET status='DISABLED' WHERE id=?",OPERATOR_ID);
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try { rejectClaimAndShip(staff,shipment); }
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        finally { jdbcTemplate.update("UPDATE sys_user SET status='ACTIVE' WHERE id=?",OPERATOR_ID); }
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='FULFILLMENT_OPERATOR'");
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try { rejectClaimAndShip(staff,shipment); }
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        finally { jdbcTemplate.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='FULFILLMENT_OPERATOR'"); }
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_shipment WHERE id=?",String.class,shipment)).isEqualTo("PICKING");
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type='SHIP_DEDUCT' AND order_id=?",Integer.class,ORDER_ONE_ID)).isZero();
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证缓存中的管理员身份降级后不能认领或发货未分配仓库。
    void cachedAdministratorDowngradeCannotClaimOrShipAnUnassignedWarehouse() throws Exception {
        // 准备admin：为真实认证链路生成签名测试访问令牌所得结果。
        String admin=signedBearer(ADMIN_ID);
        // 准备发货单数据：使用真实签名测试令牌提交认领请求所得结果。
        long shipment=signedClaim(ORDER_THREE_ID,WAREHOUSE_TWO_ID,admin);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR') WHERE user_id=?",ADMIN_ID);
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try {
            // 断言通过测试探针读取 RBAC 缓存中的角色集合符合本场景期望。
            assertThat(com.example.smartmall.test.FulfillmentAuthorizationProbe.roles(tokenContext,ADMIN_ID))
                // 断言数据库中已降级的账号，其 RBAC 缓存仍残留平台管理员角色，验证业务会拒绝依赖旧缓存越权。
                    .contains("PLATFORM_ADMIN");
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post(claimUrl(ORDER_ONE_ID,WAREHOUSE_TWO_ID)).header("Authorization",admin))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isForbidden());
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post(shipUrl(shipment)).header("Authorization",admin)
                    // 指定本次请求正文按 JSON 类型处理。
                    .contentType(MediaType.APPLICATION_JSON).content(shippingBody("CURRENT-ADMIN",0)))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isForbidden());
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_shipment WHERE id=?",String.class,shipment)).isEqualTo("PICKING");
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        } finally {
            // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
            jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='PLATFORM_ADMIN') WHERE user_id=?",ADMIN_ID);
        }
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证具备两项显式权限的自定义角色只能认领发货已分配仓库。
    void explicitCustomRoleWithBothGrantsCanClaimAndShipOnlyItsWarehouse() throws Exception {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("INSERT INTO sys_role(id,role_code,role_name,built_in,status) VALUES (957101,'SYNTHETIC_FULFILLMENT','Synthetic fulfillment',0,'ACTIVE')");
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 957101,id FROM sys_permission WHERE permission_code IN ('fulfillment:manage','order:read-authorized')");
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("UPDATE sys_user_role SET role_id=957101 WHERE user_id=?",VIEWER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id,assigned_by) VALUES (?,?,?)",VIEWER_ID,WAREHOUSE_ONE_ID,ADMIN_ID);
        // 准备custom：为真实认证链路生成签名测试访问令牌所得结果。
        String custom=signedBearer(VIEWER_ID);
        // VIEWER_ID is also used in the older journey; invalidate only its synthetic cache key.
        // 使指定测试账号的授权缓存失效，让下一请求重新读取已提交的数据库权限。
        com.example.smartmall.test.TestAccessTokens.invalidateAuthorization(tokenContext,VIEWER_ID);
        // 准备发货单数据：使用真实签名测试令牌提交认领请求所得结果。
        long shipment=signedClaim(ORDER_TWO_ID,WAREHOUSE_ONE_ID,custom);
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_THREE_ID,WAREHOUSE_TWO_ID)).header("Authorization",custom))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipment)).header("Authorization",custom)
                // 指定本次请求正文按 JSON 类型处理。
                .contentType(MediaType.APPLICATION_JSON).content(shippingBody("CUSTOM-GRANTED",0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk());
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT actor_user_id FROM mall_inventory_log WHERE order_id=? AND biz_type='SHIP_DEDUCT'",Long.class,ORDER_TWO_ID)).isEqualTo(VIEWER_ID);
        // 使指定测试账号的授权缓存失效，让下一请求重新读取已提交的数据库权限。
        com.example.smartmall.test.TestAccessTokens.invalidateAuthorization(tokenContext,VIEWER_ID);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证认领写入后已提交的撤权使订单与发货单一起回滚并允许恢复后重试。
    void committedRevocationAfterClaimWriteRollsBackOrderAndShipmentThenRecovers() throws Exception {
        // 准备staff：为真实认证链路生成签名测试访问令牌所得结果。
        String staff=signedBearer(OPERATOR_ID);
        // 在真实组件调用边界注册测试回调，模拟提交撤权或依赖断开并观察事务结果。
        org.mockito.Mockito.doAnswer(invocation -> {
            // 准备本次处理结果：执行被监视真实组件的原始逻辑，再在指定边界注入测试变化所得结果。
            Object result=invocation.callRealMethod();
            // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_shipment WHERE order_id=?",Integer.class,ORDER_ONE_ID)).isEqualTo(1);
            // 在当前参数位置传入在独立已提交事务中撤销履约权限，模拟业务处理中发生的实时撤权所得结果。
            independentlyRevokeFulfillmentPermission();
            // 返回本次处理结果。
            return result;
        // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
        }).when(claimFaultRepository).insertClaim(org.mockito.ArgumentMatchers.any());
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try {
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post(claimUrl(ORDER_ONE_ID,WAREHOUSE_ONE_ID)).header("Authorization",staff))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"));
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_order WHERE id=?",String.class,ORDER_ONE_ID)).isEqualTo("PAID");
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_order WHERE id=?",Integer.class,ORDER_ONE_ID)).isEqualTo(2);
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_shipment WHERE order_id=?",Integer.class,ORDER_ONE_ID)).isZero();
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE order_id=?",Integer.class,ORDER_ONE_ID)).isZero();
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        } finally {
            // 在当前参数位置传入恢复测试场景撤销的履约授权，以验证后续请求可以恢复所得结果。
            restoreFulfillmentPermission();
            // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
            org.mockito.Mockito.doCallRealMethod().when(claimFaultRepository).insertClaim(org.mockito.ArgumentMatchers.any());
        }
        // 在当前参数位置传入使用真实签名测试令牌提交认领请求所得结果。
        signedClaim(ORDER_ONE_ID,WAREHOUSE_ONE_ID,staff);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证发货写入后已提交的撤权使全部事实回滚并支持恢复后重试。
    void committedRevocationAfterShipmentWritesRollsBackEveryFactThenRecovers() throws Exception {
        // 准备staff：为真实认证链路生成签名测试访问令牌所得结果。
        String staff=signedBearer(OPERATOR_ID);
        // 准备发货单数据：使用真实签名测试令牌提交认领请求所得结果。
        long shipment=signedClaim(ORDER_TWO_ID,WAREHOUSE_ONE_ID,staff);
        // 准备变更前的：由JDBC 参数化查询与写入入口、数据版本号、记录编号组成的当前调用数据。
        var before=jdbcTemplate.queryForMap("SELECT on_hand_qty,reserved_qty,version FROM mall_inventory WHERE id=?",INVENTORY_ONE_ID);
        // 在真实组件调用边界注册测试回调，模拟提交撤权或依赖断开并观察事务结果。
        org.mockito.Mockito.doAnswer(invocation -> {
            // 准备本次处理结果：执行被监视真实组件的原始逻辑，再在指定边界注入测试变化所得结果。
            Object result=invocation.callRealMethod();
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_shipment WHERE id=?",String.class,shipment)).isEqualTo("SHIPPED");
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE order_id=? AND biz_type='SHIP_DEDUCT'",Integer.class,ORDER_TWO_ID)).isEqualTo(1);
            // 在当前参数位置传入在独立已提交事务中撤销履约权限，模拟业务处理中发生的实时撤权所得结果。
            independentlyRevokeFulfillmentPermission();
            // 返回本次处理结果。
            return result;
        // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
        }).when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try {
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post(shipUrl(shipment)).header("Authorization",staff)
                    // 指定本次请求正文按 JSON 类型处理。
                    .contentType(MediaType.APPLICATION_JSON).content(shippingBody("REVOKED-AFTER-WRITES",0)))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"));
            // 断言由JDBC 参数化查询与写入入口、数据版本号、记录编号组成的当前调用数据符合本场景期望。
            assertThat(jdbcTemplate.queryForMap("SELECT on_hand_qty,reserved_qty,version FROM mall_inventory WHERE id=?",INVENTORY_ONE_ID)).isEqualTo(before);
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_shipment WHERE id=?",String.class,shipment)).isEqualTo("PICKING");
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_shipment WHERE id=?",Integer.class,shipment)).isZero();
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE order_id=? AND biz_type='SHIP_DEDUCT'",Integer.class,ORDER_TWO_ID)).isZero();
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_shipment_event WHERE shipment_id=?",Integer.class,shipment)).isZero();
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT shipped_qty FROM mall_order_item WHERE order_id=?",Integer.class,ORDER_TWO_ID)).isZero();
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_order WHERE id=?",String.class,ORDER_TWO_ID)).isEqualTo("PICKING");
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_order WHERE id=?",Integer.class,ORDER_TWO_ID)).isEqualTo(2);
        // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
        } finally {
            // 在当前参数位置传入恢复测试场景撤销的履约授权，以验证后续请求可以恢复所得结果。
            restoreFulfillmentPermission();
            // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
            org.mockito.Mockito.doCallRealMethod().when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        }
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipment)).header("Authorization",staff)
                // 指定本次请求正文按 JSON 类型处理。
                .contentType(MediaType.APPLICATION_JSON).content(shippingBody("REVOKED-AFTER-WRITES",0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk());
    }

    // 使用真实签名测试令牌提交认领请求。
    private long signedClaim(long order,long warehouse,String token) throws Exception {
        // 准备接口响应正文：验证认领分组Url所得结果。
        String body=mockMvc.perform(post(claimUrl(order,warehouse)).header("Authorization",token))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        // 返回把规格 JSON 解析为便于遍历的节点树所得结果。
        return Long.parseLong(objectMapper.readTree(body).path("data").path("shipmentId").asText());
    }

    // 断言当前令牌提交认领与发货都被拒绝且业务事实未变化。
    private void rejectClaimAndShip(String token,long shipment) throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_TWO_ID,WAREHOUSE_ONE_ID)).header("Authorization",token))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"));
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipment)).header("Authorization",token)
                // 指定本次请求正文按 JSON 类型处理。
                .contentType(MediaType.APPLICATION_JSON).content(shippingBody("CURRENT-REVOKED",0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 在独立已提交事务中撤销履约权限，模拟业务处理中发生的实时撤权。
    private void independentlyRevokeFulfillmentPermission() throws Exception {
        // 为当前测试或事务提供延迟执行的业务回调。
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
            try (var connection=faultDataSource.getConnection();var statement=connection.prepareStatement(
                    // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                    "UPDATE sys_permission SET permission_code='synthetic:revoked-fulfillment' WHERE permission_code='fulfillment:manage'")) {
                // 确认独立测试连接会立即提交权限撤销，避免把未提交变更误当作实时撤权。
                assertThat(connection.getAutoCommit()).isTrue();
                // 按 SQL 占位符位置绑定当前认领商品的编号或数量。
                statement.setQueryTimeout(2);
                // 断言由当前批量写入的 JDBC 预编译语句组成的当前调用数据符合本场景期望。
                assertThat(statement.executeUpdate()).isEqualTo(1);
            // 把测试中的 SQL 连接故障转换为运行时异常，供事务回滚路径验证。
            } catch (java.sql.SQLException failure) { throw new IllegalStateException(failure); }
        // 等待独立事务任务至多五秒，确保权限撤销已经提交并对被测事务可见。
        }).get(5,java.util.concurrent.TimeUnit.SECONDS);
    }

    // 恢复测试场景撤销的履约授权，以验证后续请求可以恢复。
    private void restoreFulfillmentPermission() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("UPDATE sys_permission SET permission_code='fulfillment:manage' WHERE permission_code='synthetic:revoked-fulfillment'");
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证履约入口要求认证且同时具备履约管理与授权订单读取权限。
    void requiresAuthenticationAndBothFulfillmentPermissions() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isUnauthorized());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(jwt().jwt(token -> token.subject(Long.toString(VIEWER_ID)))))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(jwt().jwt(token -> token.subject(Long.toString(VIEWER_ID)))
                                // 为测试令牌声明角色和权限；是否可操作仍由服务实时数据库复验决定。
                                .authorities(new SimpleGrantedAuthority("fulfillment:manage"))))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(jwt().jwt(token -> token.subject(Long.toString(VIEWER_ID)))
                                // 为测试令牌声明角色和权限；是否可操作仍由服务实时数据库复验决定。
                                .authorities(new SimpleGrantedAuthority("fulfillment:manage"))))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden());

        // 准备发货单编号：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        long shipmentId = claim(
                // 按调用顺序传入测试订单一编号、测试仓库一编号、构造带管理员角色和测试权限的请求身份所得结果。
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, platformAdministrator());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipmentId))
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("TRACK-UNAUTHENTICATED", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isUnauthorized());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(jwt().jwt(token -> token.subject(Long.toString(VIEWER_ID)))
                                // 为测试令牌声明角色和权限；是否可操作仍由服务实时数据库复验决定。
                                .authorities(new SimpleGrantedAuthority("fulfillment:manage")))
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("TRACK-MISSING-PERMISSION", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden());

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT status FROM mall_shipment WHERE id = ?", String.class, shipmentId))
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo("PICKING");
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证只返回授权仓库分组且收件信息已经脱敏。
    void returnsOnlyAuthorizedWarehouseGroupsWithMaskedRecipientData() throws Exception {
        // 准备接口响应数据：由模拟 HTTP 测试入口、订单访问或状态流转依赖替身组成的当前调用数据。
        String response = mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].orderId")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(ORDER_ONE_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].warehouse.id")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(WAREHOUSE_ONE_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].recipient.receiver").value("李**"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].recipient.phone").value("138****8000"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].recipient.detail").value("科技园***"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].lines[0].remainingQuantity").value(2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[1].orderId")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(ORDER_TWO_ID)))
                // 取得模拟 HTTP 调用的执行结果以继续验证。
                .andReturn().getResponse().getContentAsString();

        // 断言接口响应数据符合本场景期望。
        assertThat(response)
                // 断言响应不含原始收件姓名或完整手机号，核验脱敏效果。
                .doesNotContain("李小明")
                // 断言响应不含原始收件姓名或完整手机号，核验脱敏效果。
                .doesNotContain("13800138000")
                // 断言响应不含原始收件姓名或完整手机号，核验脱敏效果。
                .doesNotContain("科技园88号8栋");
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证管理员能读取全部仓库的待履约分组。
    void administratorCanReadAllWarehouseGroups() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(platformAdministrator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(4))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[1].orderId")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(ORDER_ONE_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[1].warehouse.id")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(WAREHOUSE_TWO_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[3].orderId")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(ORDER_THREE_ID)));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证按仓库状态支付时间筛选并以固定顺序分页。
    void filtersByWarehouseStatusPaidRangeAndPaginatesInFixedOrder() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        // 设置仓库编号测试筛选值，验证对应的筛选或边界规则。
                        .queryParam("warehouseId", Long.toString(WAREHOUSE_TWO_ID))
                        // 设置当前状态测试筛选值，验证对应的筛选或边界规则。
                        .queryParam("status", "PAID")
                        // 设置支付时间范围下界测试筛选值，验证对应的筛选或边界规则。
                        .queryParam("paidFrom", "2026-10-02T10:30:00Z")
                        // 设置支付时间范围上界测试筛选值，验证对应的筛选或边界规则。
                        .queryParam("paidTo", "2026-10-02T12:00:00Z")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(platformAdministrator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(1))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].orderId")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(ORDER_THREE_ID)));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        // 设置请求页码测试筛选值，验证对应的筛选或边界规则。
                        .queryParam("page", "2")
                        // 设置每页条数测试筛选值，验证对应的筛选或边界规则。
                        .queryParam("size", "1")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].orderId")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(ORDER_TWO_ID)));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证筛选参数校验不会扩大账号当前仓库范围。
    void validatesFiltersWithoutExpandingWarehouseScope() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        // 设置仓库编号测试筛选值，验证对应的筛选或边界规则。
                        .queryParam("warehouseId", Long.toString(WAREHOUSE_TWO_ID))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(0));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        // 设置当前状态测试筛选值，验证对应的筛选或边界规则。
                        .queryParam("status", "SHIPPED")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        // 设置支付时间范围下界测试筛选值，验证对应的筛选或边界规则。
                        .queryParam("paidFrom", "2026-10-03T00:00:00Z")
                        // 设置支付时间范围上界测试筛选值，验证对应的筛选或边界规则。
                        .queryParam("paidTo", "2026-10-02T00:00:00Z")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        // 设置支付时间范围下界测试筛选值，验证对应的筛选或边界规则。
                        .queryParam("paidFrom", "not-a-date")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        // 断言参数校验响应包含当前非法输入的可定位说明。
                        org.hamcrest.Matchers.containsString("not-a-date"))));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证授权仓库分组认领成功后不再留在待认领队列。
    void claimsAuthorizedGroupAndMovesItOutOfTheUnclaimedQueue() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(result -> assertThat(result.getResponse().getHeader("Location"))
                        // 断言新建资源地址具有预期的接口路径前缀。
                        .startsWith("/api/v1/admin/fulfillment/shipments/"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.shipmentStatus").value("PICKING"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.orderId").value(Long.toString(ORDER_ONE_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.orderStatus").value("PICKING"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.orderVersion").value(3))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.warehouseId")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(WAREHOUSE_ONE_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.lines[0].quantity").value(2));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_ONE_ID))
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo("PICKING");
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：订单状态日志表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_order_status_log
                WHERE order_id = ? AND from_status = 'PAID' AND to_status = 'PICKING'
                  AND actor_user_id = ? AND actor_type = 'STAFF' AND accepted = 1
                """, Integer.class, ORDER_ONE_ID, OPERATOR_ID)).isEqualTo(1);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：发货单表、发货商品明细表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_shipment s
                JOIN mall_shipment_item si ON si.shipment_id = s.id
                WHERE s.order_id = ? AND s.warehouse_id = ? AND s.status = 'PICKING'
                  AND si.quantity = 2
                """, Integer.class, ORDER_ONE_ID, WAREHOUSE_ONE_ID)).isEqualTo(1);

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.total").value(1))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.items[0].orderId")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(ORDER_TWO_ID)));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证拒绝访问范围外的仓库且不改变订单。
    void rejectsWarehouseOutsideCurrentScopeWithoutChangingOrder() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_TWO_ID))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_ONE_ID))
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo("PAID");
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT COUNT(*) FROM mall_shipment WHERE order_id = ?",
                // 按调用顺序传入Integer 类型标记、检查时长是否为零所得结果。
                Integer.class, ORDER_ONE_ID)).isZero();
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证不在已支付或拣货状态的订单不能认领。
    void rejectsOrderOutsidePaidOrPickingState() throws Exception {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "UPDATE mall_order SET status = 'CANCELLED' WHERE id = ?", ORDER_THREE_ID);

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_THREE_ID, WAREHOUSE_TWO_ID))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(platformAdministrator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isConflict())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT COUNT(*) FROM mall_shipment WHERE order_id = ?",
                // 按调用顺序传入Integer 类型标记、检查时长是否为零所得结果。
                Integer.class, ORDER_THREE_ID)).isZero();
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证同订单同仓库重复认领返回冲突。
    void rejectsDuplicateClaimForTheSameOrderAndWarehouse() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isConflict())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：发货单表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_shipment
                WHERE order_id = ? AND warehouse_id = ?
                """, Integer.class, ORDER_ONE_ID, WAREHOUSE_ONE_ID)).isEqualTo(1);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证管理员可认领同订单不同仓库且订单只流转一次。
    void administratorCanClaimDifferentWarehousesWithOneOrderTransition() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(platformAdministrator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.orderStatus").value("PICKING"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_TWO_ID))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(platformAdministrator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.orderStatus").value("PICKING"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.warehouseId")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(WAREHOUSE_TWO_ID)));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT COUNT(*) FROM mall_shipment WHERE order_id = ?",
                // 将该统计查询结果读成整数并断言其等于预期条数，核对认领发货或库存事实。
                Integer.class, ORDER_ONE_ID)).isEqualTo(2);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：订单状态日志表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order_status_log
                WHERE order_id = ? AND from_status = 'PAID' AND to_status = 'PICKING'
                """, Integer.class, ORDER_ONE_ID)).isEqualTo(1);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证并发认领同一分组只有一个请求成功。
    void concurrentClaimsHaveExactlyOneWinner() throws Exception {
        // 创建准备门闩，等待所有并发请求到达测试边界。
        CountDownLatch ready = new CountDownLatch(2);
        // 创建起跑门闩，用于同时放行已经准备好的并发请求。
        CountDownLatch start = new CountDownLatch(1);
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            // 把当前认领或发货请求封装为并发任务，待同步门闩放行后执行。
            Callable<Integer> claim = () -> {
                // 让当前请求到达同步边界，通知或放行其他并发请求。
                ready.countDown();
                // 等待并发屏障或测试回调信号，让多个操作在指定边界相遇。
                start.await();
                // 返回验证认领分组Url所得结果。
                return mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                                // 为本次测试请求附加身份或请求处理器。
                                .with(fulfillmentOperator()))
                        // 取得模拟 HTTP 调用的执行结果以继续验证。
                        .andReturn().getResponse().getStatus();
            };
            // 准备第一个请求返回的结果：提交到并发测试线程池的请求任务。
            Future<Integer> first = executor.submit(claim);
            // 准备第二个请求返回的结果：提交到并发测试线程池的请求任务。
            Future<Integer> second = executor.submit(claim);
            // 等待并发屏障或测试回调信号，让多个操作在指定边界相遇。
            ready.await();
            // 让当前请求到达同步边界，通知或放行其他并发请求。
            start.countDown();

            // 断言构造当前测试声明的值或参数组合所得结果符合本场景期望。
            assertThat(List.of(first.get(), second.get()))
                    // 断言结果包含且仅包含指定元素。
                    .containsExactlyInAnyOrder(201, 409);
        }

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：发货单表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_shipment
                WHERE order_id = ? AND warehouse_id = ?
                """, Integer.class, ORDER_ONE_ID, WAREHOUSE_ONE_ID)).isEqualTo(1);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：订单状态日志表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order_status_log
                WHERE order_id = ? AND from_status = 'PAID' AND to_status = 'PICKING'
                """, Integer.class, ORDER_ONE_ID)).isEqualTo(1);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证跨仓订单仅在最后一组发出后推进为已发货。
    void shipsCrossWarehouseOrderAndTransitionsOrderAfterFinalGroup() throws Exception {
        // 准备firstShipmentId：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        long firstShipmentId = claim(
                // 按调用顺序传入测试订单一编号、测试仓库一编号、构造带管理员角色和测试权限的请求身份所得结果。
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, platformAdministrator());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(firstShipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(platformAdministrator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("TRACK-FQ-A", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.shipmentStatus").value("SHIPPED"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.shipmentVersion").value(1))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.orderStatus").value("PICKING"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.inventoryChanges[0].beforeOnHand").value(10))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.inventoryChanges[0].afterOnHand").value(8))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.inventoryChanges[0].beforeReserved").value(3))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.inventoryChanges[0].afterReserved").value(1));

        // 准备secondShipmentId：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        long secondShipmentId = claim(
                // 按调用顺序传入测试订单一编号、测试仓库二编号、构造带管理员角色和测试权限的请求身份所得结果。
                ORDER_ONE_ID, WAREHOUSE_TWO_ID, platformAdministrator());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(secondShipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(platformAdministrator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("TRACK-FQ-B", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.orderStatus").value("SHIPPED"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.orderVersion").value(4));

        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：物流事件表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_shipment_event (
                    id, shipment_id, event_type, event_time, location,
                    description, visible_to_user, source
                ) VALUES (?, ?, 'TRANSIT', ?, NULL, 'internal routing note', 0, 'MALL')
                """, 9_829_100_000_000_090L, secondShipmentId,
                // 将业务对象映射为接口传输结构。
                Timestamp.from(Instant.now().plusSeconds(60)));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/orders/{orderId}", ORDER_ONE_ID)
                        // 为本次测试请求附加身份或请求处理器。
                        .with(customer()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.shipment.company").value("顺丰速运"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.shipment.trackingNo").value("TRACK-FQ-B"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.shipment.events.length()").value(1))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.shipment.events[0].status").value("SHIPPED"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.shipment.events[0].actor").value("MALL"));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_ONE_ID))
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo("SHIPPED");
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：订单状态日志表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order_status_log
                WHERE order_id = ? AND from_status = 'PICKING' AND to_status = 'SHIPPED'
                  AND actor_type = 'STAFF' AND accepted = 1
                """, Integer.class, ORDER_ONE_ID)).isEqualTo(1);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：物流事件表、发货单表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_shipment_event e
                JOIN mall_shipment s ON s.id = e.shipment_id
                WHERE s.order_id = ? AND e.event_type = 'SHIPPED'
                """, Integer.class, ORDER_ONE_ID)).isEqualTo(2);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：库存变更流水表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE order_id = ? AND biz_type = 'SHIP_DEDUCT'
                """, Integer.class, ORDER_ONE_ID)).isEqualTo(2);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证使用真实签名顾客和员工令牌走通支付双仓发货与收货。
    void signedCustomerAndStaffTokensCompletePaymentToReceiptAcrossTwoWarehouses() throws Exception {
        // Start from synthetic persisted order/reservations, not a fabricated paid order transition.
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("UPDATE mall_order SET status = 'PENDING_PAYMENT', paid_amount = 0, paid_at = NULL, version = 0 WHERE id = ?", ORDER_ONE_ID);
        // 准备buyer：为真实认证链路生成签名测试访问令牌所得结果。
        String buyer = signedBearer(CUSTOMER_ID);
        // 准备otherBuyer：为真实认证链路生成签名测试访问令牌所得结果。
        String otherBuyer = signedBearer(VIEWER_ID);
        // 准备staff：为真实认证链路生成签名测试访问令牌所得结果。
        String staff = signedBearer(OPERATOR_ID);
        // 准备admin：为真实认证链路生成签名测试访问令牌所得结果。
        String admin = signedBearer(ADMIN_ID);
        // 准备支付记录：将业务字段序列化为 JSON 文本供快照或事件保存所得结果。
        String payment = objectMapper.writeValueAsString(Map.of("orderId", Long.toString(ORDER_ONE_ID), "result", "SUCCESS"));
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post("/api/v1/payments/mock-pay").header("Authorization", otherBuyer)
                        // 附加幂等重放标记或本次请求需要的 HTTP 头。
                        .header("Idempotency-Key", "fq-journey-foreign").contentType(MediaType.APPLICATION_JSON).content(payment))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isNotFound());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post("/api/v1/payments/mock-pay").header("Authorization", buyer)
                        // 附加幂等重放标记或本次请求需要的 HTTP 头。
                        .header("Idempotency-Key", "fq-journey-pay").contentType(MediaType.APPLICATION_JSON).content(payment))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.amount").value("100.00"));
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post("/api/v1/payments/mock-pay").header("Authorization", buyer)
                        // 附加幂等重放标记或本次请求需要的 HTTP 头。
                        .header("Idempotency-Key", "fq-journey-pay").contentType(MediaType.APPLICATION_JSON).content(payment))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID)).header("Authorization", buyer))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_TWO_ID)).header("Authorization", staff))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden());
        // 准备第一个请求返回的结果：验证认领分组Url所得结果。
        String first = mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID)).header("Authorization", staff))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        // 准备shipmentOne：把规格 JSON 解析为便于遍历的节点树所得结果。
        long shipmentOne = Long.parseLong(objectMapper.readTree(first).path("data").path("shipmentId").asText());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipmentOne)).header("Authorization", staff).contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("JOURNEY-A", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.orderStatus").value("PICKING"));
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_ONE_ID).header("Authorization", buyer))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isConflict());
        // 准备第二个请求返回的结果：验证认领分组Url所得结果。
        String second = mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_TWO_ID)).header("Authorization", admin))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        // 准备shipmentTwo：把规格 JSON 解析为便于遍历的节点树所得结果。
        long shipmentTwo = Long.parseLong(objectMapper.readTree(second).path("data").path("shipmentId").asText());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipmentTwo)).header("Authorization", staff).contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("JOURNEY-B", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipmentTwo)).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("JOURNEY-B", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.orderStatus").value("SHIPPED"));
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_ONE_ID).header("Authorization", otherBuyer))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isNotFound());
        // 按循环边界逐项处理数据，更新索引后继续下一项。
        for (int i = 0; i < 2; i++) {
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_ONE_ID).header("Authorization", buyer))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));
        }
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_payment WHERE order_id = ? AND status = 'SUCCESS'", Integer.class, ORDER_ONE_ID)).isEqualTo(1);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE order_id = ? AND to_status = 'COMPLETED' AND accepted = 1", Integer.class, ORDER_ONE_ID)).isEqualTo(1);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE order_id = ? AND biz_type = 'SHIP_DEDUCT'", Integer.class, ORDER_ONE_ID)).isEqualTo(2);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT on_hand_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isEqualTo(8);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT on_hand_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_TWO_ID)).isEqualTo(9);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT SUM(reserved_qty) FROM mall_inventory WHERE id IN (?, ?)", Integer.class, INVENTORY_ONE_ID, INVENTORY_TWO_ID)).isEqualTo(2);
    }

    // 为真实认证链路生成签名测试访问令牌。
    private String signedBearer(long userId) {
        // Deliberately omit role claims: the real converter must load persisted RBAC assignments.
        // 返回由用户编号组成的当前调用数据。
        return com.example.smartmall.test.TestAccessTokens.bearerWithoutRoleClaims(tokenContext, userId);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证库存扣减后断开依赖时回滚发货，恢复后可重试。
    void disconnectAfterStockDeductionRollsBackShipmentAndCanRecover() throws Exception {
        // 准备发货单数据：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        long shipment = claim(ORDER_ONE_ID, WAREHOUSE_ONE_ID, fulfillmentOperator());
        // 准备订单版本号：参数化 SQL 返回的单值查询结果。
        int orderVersion = jdbcTemplate.queryForObject("SELECT version FROM mall_order WHERE id = ?", Integer.class, ORDER_ONE_ID);
        // 创建armed：在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
        var armed = new java.util.concurrent.atomic.AtomicBoolean(true);
        // 在真实组件调用边界注册测试回调，模拟提交撤权或依赖断开并观察事务结果。
        org.mockito.Mockito.doAnswer(call -> {
            // 当仅在预设状态未被使用时触发一次故障注入所得结果时处理此分支。
            if (armed.compareAndSet(true, false)) {
                // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
                assertThat(jdbcTemplate.queryForObject("SELECT on_hand_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isEqualTo(8);
                // 在测试故障点断开当前数据库事务，核验整笔发货回滚。
                com.example.smartmall.test.MySqlTransactionDisconnect.killCurrentTransaction(jdbcTemplate, faultDataSource);
            }
            // 返回执行被监视真实组件的原始逻辑，再在指定边界注入测试变化所得结果。
            return call.callRealMethod();
        // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
        }).when(faultRepository).insertInventoryDeduction(org.mockito.ArgumentMatchers.any());
        // 准备接口响应数据：验证发货Url所得结果。
        var response = mockMvc.perform(post(shipUrl(shipment)).with(fulfillmentOperator()).contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("DISCONNECT-RECOVERY", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ERR-009"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Retry-After", "1"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", "no-store"))
                // 取得模拟 HTTP 调用的执行结果以继续验证。
                .andReturn().getResponse().getContentAsString();
        // 断言断言对外响应不包含底层驱动详情或未脱敏的用户信息所得结果符合本场景期望。
        assertThat(response).doesNotContain("jdbc:mysql", "smart_mall_test", "Communications link", "HikariPool");
        // 断言armed符合本场景期望。
        assertThat(armed).isFalse();
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT on_hand_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isEqualTo(10);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT reserved_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isEqualTo(3);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isZero();
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT SUM(shipped_qty) FROM mall_order_item WHERE order_id = ?", Integer.class, ORDER_ONE_ID)).isZero();
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_shipment WHERE id = ?", String.class, shipment)).isEqualTo("PICKING");
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_shipment WHERE id = ?", Integer.class, shipment)).isZero();
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_order WHERE id = ?", Integer.class, ORDER_ONE_ID)).isEqualTo(orderVersion);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE order_id = ? AND biz_type = 'SHIP_DEDUCT'", Integer.class, ORDER_ONE_ID)).isZero();
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_shipment_event WHERE shipment_id = ?", Integer.class, shipment)).isZero();
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipment)).with(fulfillmentOperator()).contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("DISCONNECT-RECOVERY", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.shipmentStatus").value("SHIPPED"));
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipment)).with(fulfillmentOperator()).contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("DISCONNECT-RECOVERY", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isConflict());
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT on_hand_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isEqualTo(8);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE order_id = ? AND biz_type = 'SHIP_DEDUCT'", Integer.class, ORDER_ONE_ID)).isEqualTo(1);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证授权范围外的仓库不能执行发货。
    void rejectsShippingOutsideWarehouseScope() throws Exception {
        // 准备发货单编号：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        long shipmentId = claim(
                // 按调用顺序传入测试订单一编号、测试仓库二编号、构造带管理员角色和测试权限的请求身份所得结果。
                ORDER_ONE_ID, WAREHOUSE_TWO_ID, platformAdministrator());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("TRACK-FORBIDDEN", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT status FROM mall_shipment WHERE id = ?", String.class, shipmentId))
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo("PICKING");
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证追加可见物流事件、去重重放且顾客看不到内部备注。
    void appendsVisibleEventsAndDeduplicatesReplayWhileHidingInternalNotes() throws Exception {
        // 准备发货单编号：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        long shipmentId = claim(
                // 按调用顺序传入测试订单一编号、测试仓库一编号、构造仅具备履约相关声明权限的测试员工身份所得结果。
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, fulfillmentOperator());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("TRACK-EVENTS", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk());

        // 准备交付承运商时间：读取最新持久化事件时间，核验数据库毫秒精度所得结果。
        Instant shippedAt = latestEventTime(shipmentId);
        // 准备transitBody：构造物流事件的测试 JSON 载荷所得结果。
        String transitBody = eventBody(
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "TRANSIT", shippedAt.plusSeconds(60), "深圳转运中心", "已到达转运中心", true);
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(eventUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(transitBody))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.eventType").value("TRANSIT"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.source").value("MALL"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.replayed").value(false));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(eventUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(transitBody))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.replayed").value(true));

        // 准备transitAt：读取最新持久化事件时间，核验数据库毫秒精度所得结果。
        Instant transitAt = latestEventTime(shipmentId);
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(eventUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(eventBody(
                                // 传入本分支使用的固定文本说明或测试载荷片段。
                                "EXCEPTION", transitAt.plusSeconds(60), null,
                                // 传入本分支使用的固定文本说明或测试载荷片段。
                                "内部物流备注", false)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(get("/api/v1/orders/{orderId}", ORDER_ONE_ID)
                        // 为本次测试请求附加身份或请求处理器。
                        .with(customer()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.shipment.events.length()").value(2))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.shipment.events[0].status").value("TRANSIT"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(eventUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(eventBody(
                                // 传入本分支使用的固定文本说明或测试载荷片段。
                                "PICKED", transitAt.minusSeconds(1), null,
                                // 传入本分支使用的固定文本说明或测试载荷片段。
                                "过期事件", true)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isUnprocessableEntity())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：物流事件表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_shipment_event
                WHERE shipment_id = ? AND event_type = 'TRANSIT'
                """, Integer.class, shipmentId)).isEqualTo(1);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证不能为授权范围外的仓库发货单追加事件。
    void rejectsShipmentEventOutsideWarehouseScope() throws Exception {
        // 准备发货单编号：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        long shipmentId = claim(
                // 按调用顺序传入测试订单一编号、测试仓库二编号、构造带管理员角色和测试权限的请求身份所得结果。
                ORDER_ONE_ID, WAREHOUSE_TWO_ID, platformAdministrator());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(eventUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(eventBody(
                                // 传入本分支使用的固定文本说明或测试载荷片段。
                                "PICKED", Instant.now(), null, "已拣货", true)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证只有平台管理员可提交模拟物流事件。
    void acceptsMockLogisticsEventOnlyFromPlatformAdministrator() throws Exception {
        // 准备发货单编号：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        long shipmentId = claim(
                // 按调用顺序传入测试订单一编号、测试仓库一编号、构造带管理员角色和测试权限的请求身份所得结果。
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, platformAdministrator());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(platformAdministrator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("TRACK-MOCK", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk());

        // 准备eventBody：构造物流事件的测试 JSON 载荷所得结果。
        String eventBody = eventBody(
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "TRANSIT", latestEventTime(shipmentId).plusSeconds(60),
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Mock hub", "Mock transit event", true);
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(mockEventUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(platformAdministrator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(eventBody))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.source").value("MOCK_LOGISTICS"));

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(mockEventUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(eventBody))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证重复发货返回冲突且不二次扣减库存。
    void rejectsDuplicateShippingWithoutDoubleDeduction() throws Exception {
        // 准备发货单编号：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        long shipmentId = claim(
                // 按调用顺序传入测试订单一编号、测试仓库一编号、构造仅具备履约相关声明权限的测试员工身份所得结果。
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, fulfillmentOperator());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("TRACK-ONCE", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("TRACK-TWICE", 1)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isConflict())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：库存变更流水表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE order_id = ? AND warehouse_id = ? AND biz_type = 'SHIP_DEDUCT'
                """, Integer.class, ORDER_ONE_ID, WAREHOUSE_ONE_ID)).isEqualTo(1);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT on_hand_qty FROM mall_inventory WHERE id = ?",
                // 将该统计查询结果读成整数并断言其等于预期条数，核对认领发货或库存事实。
                Integer.class, INVENTORY_ONE_ID)).isEqualTo(8);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证发货参数不合法时在任何业务事实修改前拒绝。
    void validatesShippingRequestBeforeChangingFacts() throws Exception {
        // 准备发货单编号：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        long shipmentId = claim(
                // 按调用顺序传入测试订单一编号、测试仓库一编号、构造仅具备履约相关声明权限的测试员工身份所得结果。
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, fulfillmentOperator());

        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post(shipUrl(shipmentId))
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content(shippingBody("bad tracking", 0)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT status FROM mall_shipment WHERE id = ?", String.class, shipmentId))
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo("PICKING");
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT on_hand_qty FROM mall_inventory WHERE id = ?",
                // 将该统计查询结果读成整数并断言其等于预期条数，核对认领发货或库存事实。
                Integer.class, INVENTORY_ONE_ID)).isEqualTo(10);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证并发发货只有一个请求成功且不重复扣库存。
    void concurrentShippingHasExactlyOneWinner() throws Exception {
        // 准备发货单编号：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        long shipmentId = claim(
                // 按调用顺序传入测试订单二编号、测试仓库一编号、构造仅具备履约相关声明权限的测试员工身份所得结果。
                ORDER_TWO_ID, WAREHOUSE_ONE_ID, fulfillmentOperator());
        // 创建准备门闩，等待所有并发请求到达测试边界。
        CountDownLatch ready = new CountDownLatch(2);
        // 创建起跑门闩，用于同时放行已经准备好的并发请求。
        CountDownLatch start = new CountDownLatch(1);
        // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            // 把当前认领或发货请求封装为并发任务，待同步门闩放行后执行。
            Callable<Integer> ship = () -> {
                // 让当前请求到达同步边界，通知或放行其他并发请求。
                ready.countDown();
                // 等待并发屏障或测试回调信号，让多个操作在指定边界相遇。
                start.await();
                // 返回验证发货Url所得结果。
                return mockMvc.perform(post(shipUrl(shipmentId))
                                // 为本次测试请求附加身份或请求处理器。
                                .with(fulfillmentOperator())
                                // 指定本次请求正文按 JSON 类型处理。
                                .contentType(MediaType.APPLICATION_JSON)
                                // 设置本次请求 JSON 载荷。
                                .content(shippingBody(
                                        // 传入本分支使用的固定文本说明或测试载荷片段。
                                        "TRACK-CONCURRENT-" + Thread.currentThread().threadId(),
                                        // 在当前参数位置传入0 这一固定数值。
                                        0)))
                        // 取得模拟 HTTP 调用的执行结果以继续验证。
                        .andReturn().getResponse().getStatus();
            };
            // 准备第一个请求返回的结果：提交到并发测试线程池的请求任务。
            Future<Integer> first = executor.submit(ship);
            // 准备第二个请求返回的结果：提交到并发测试线程池的请求任务。
            Future<Integer> second = executor.submit(ship);
            // 等待并发屏障或测试回调信号，让多个操作在指定边界相遇。
            ready.await();
            // 让当前请求到达同步边界，通知或放行其他并发请求。
            start.countDown();

            // 断言构造当前测试声明的值或参数组合所得结果符合本场景期望。
            assertThat(List.of(first.get(), second.get()))
                    // 断言结果包含且仅包含指定元素。
                    .containsExactlyInAnyOrder(200, 409);
        }

        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：库存变更流水表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE order_id = ? AND warehouse_id = ? AND biz_type = 'SHIP_DEDUCT'
                """, Integer.class, ORDER_TWO_ID, WAREHOUSE_ONE_ID)).isEqualTo(1);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        assertThat(jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_TWO_ID))
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo("SHIPPED");
    }

    // 声明返回模拟 HTTP 请求身份处理器的方法类型。
    private org.springframework.security.test.web.servlet.request
            // 构造仅具备履约相关声明权限的测试员工身份。
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor fulfillmentOperator() {
        // 返回验证jwt所得结果。
        return jwt()
                // 将测试身份的用户编号放入令牌 subject 声明。
                .jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                // 为测试令牌声明角色和权限；是否可操作仍由服务实时数据库复验决定。
                .authorities(
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"),
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("fulfillment:manage"),
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("order:read-authorized"));
    }

    // 验证认领分组Url。
    private String claimUrl(long orderId, long warehouseId) {
        // 返回固定文本“/api/v1/admin/fulfillment/orders/”加订单编号。
        return "/api/v1/admin/fulfillment/orders/" + orderId
                // 按当前表达式继续组合固定文本“/warehouses/”加仓库编号加固定文本“/claim”。
                + "/warehouses/" + warehouseId + "/claim";
    }

    // 验证认领分组。
    private long claim(
            // 声明订单编号。
            long orderId,
            // 声明仓库编号。
            long warehouseId,
            // 在当前参数位置传入由本次接口请求组成的当前调用数据。
            org.springframework.security.test.web.servlet.request
                    // 声明当前登录主体。
                    .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor principal)
            // 接收 Exception，作为当前调用或记录的数据。
            throws Exception {
        // 准备接口响应数据：验证认领分组Url所得结果。
        String response = mockMvc.perform(post(claimUrl(orderId, warehouseId)).with(principal))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isCreated())
                // 取得模拟 HTTP 调用的执行结果以继续验证。
                .andReturn().getResponse().getContentAsString();
        // 返回把规格 JSON 解析为便于遍历的节点树所得结果。
        return Long.parseLong(objectMapper.readTree(response)
                // 从测试 JSON 响应读取声明的字段节点。
                .path("data").path("shipmentId").asText());
    }

    // 验证发货Url。
    private String shipUrl(long shipmentId) {
        // 返回固定文本“/api/v1/admin/fulfillment/shipments/”加发货单编号加固定文本“/ship”。
        return "/api/v1/admin/fulfillment/shipments/" + shipmentId + "/ship";
    }

    // 生成指定发货单普通物流事件接口地址。
    private String eventUrl(long shipmentId) {
        // 返回固定文本“/api/v1/admin/fulfillment/shipments/”加发货单编号加固定文本“/events”。
        return "/api/v1/admin/fulfillment/shipments/" + shipmentId + "/events";
    }

    // 生成指定发货单模拟物流事件接口地址。
    private String mockEventUrl(long shipmentId) {
        // 返回固定文本“/api/v1/admin/fulfillment/shipments/”加发货单编号加固定文本“/mock-events”。
        return "/api/v1/admin/fulfillment/shipments/" + shipmentId + "/mock-events";
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证小于毫秒精度的事件按数据库精度进行重放和排序。
    void subMillisecondEventsUseStoredPrecisionForReplayAndOrdering() throws Exception {
        // 准备admin：为真实认证链路生成签名测试访问令牌所得结果。
        String admin = signedBearer(ADMIN_ID);
        // 逐项处理同时覆盖普通物流与模拟物流的真假模式数组，每次取出一个是否使用模拟物流授权路径。
        for (boolean mockLogistics : new boolean[] {false, true}) {
            // 准备发货单数据：使用真实签名测试令牌提交认领请求所得结果。
            long shipment = signedClaim(mockLogistics ? ORDER_THREE_ID : ORDER_ONE_ID,
                    // 按调用顺序传入按“是否使用模拟物流授权路径”选择测试仓库二编号或测试仓库一编号、admin。
                    mockLogistics ? WAREHOUSE_TWO_ID : WAREHOUSE_ONE_ID, admin);
            // 准备url：按“是否使用模拟物流授权路径”选择生成指定发货单模拟物流事件接口地址所得结果或生成指定发货单普通物流事件接口地址所得结果。
            String url = mockLogistics ? mockEventUrl(shipment) : eventUrl(shipment);
            // 准备incoming：按 ISO-8601 文本解析的固定 UTC 时刻。
            Instant incoming = Instant.parse("2026-10-30T08:09:10.123456789Z");
            // 准备stored：按 ISO-8601 文本解析的固定 UTC 时刻。
            Instant stored = Instant.parse("2026-10-30T08:09:10.123Z");
            // 准备接口响应正文：构造物流事件的测试 JSON 载荷所得结果。
            String body = eventBody("PICKED", incoming, "Precision depot", "Synthetic precision event", true);
            // 准备第一个请求返回的结果：提交带指定时间精度的事件请求并返回结果所得结果。
            var first = precisionEvent(url, admin, body, 201, false, stored);
            // 准备消息事件编号：从测试 JSON 响应读取声明的字段节点所得结果。
            String eventId = first.path("eventId").asText();
            // 断言读取最新持久化事件时间，核验数据库毫秒精度所得结果符合本场景期望。
            assertThat(latestEventTime(shipment)).isEqualTo(stored);

            // 断言提交带指定时间精度的事件请求并返回结果所得结果符合本场景期望。
            assertThat(precisionEvent(url, admin, body, 200, true, stored).path("eventId").asText())
                    // 断言实际值与本场景给定的期望值相等。
                    .isEqualTo(eventId);
            // 准备fractionVariant：构造物流事件的测试 JSON 载荷所得结果。
            String fractionVariant = eventBody("PICKED", Instant.parse("2026-10-30T08:09:10.123999999Z"),
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Precision depot", "Synthetic precision event", true);
            // 断言提交带指定时间精度的事件请求并返回结果所得结果符合本场景期望。
            assertThat(precisionEvent(url, admin, fractionVariant, 200, true, stored).path("eventId").asText())
                    // 断言实际值与本场景给定的期望值相等。
                    .isEqualTo(eventId);
            // 断言统计发货单物流事件条数，验证新增重放和回滚效果所得结果符合本场景期望。
            assertThat(eventCount(shipment)).isEqualTo(1);

            // 以管理员身份提交精度边界物流事件，核验落库时间与接口响应一致。
            precisionEvent(url, admin, eventBody("PICKED", incoming, "Precision depot",
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Different synthetic description", true), 201, false, stored);
            // 以管理员身份提交精度边界物流事件，核验落库时间与接口响应一致。
            precisionEvent(url, admin, eventBody("TRANSIT", Instant.parse("2026-10-30T08:09:10.124999999Z"),
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Precision depot", "Later synthetic event", true), 201, false,
                    // 在当前参数位置传入按 ISO-8601 文本解析的固定 UTC 时刻。
                    Instant.parse("2026-10-30T08:09:10.124Z"));
            // 断言提交带指定时间精度的事件请求并返回结果所得结果符合本场景期望。
            assertThat(precisionEvent(url, admin, body, 200, true, stored).path("eventId").asText())
                    // 断言实际值与本场景给定的期望值相等。
                    .isEqualTo(eventId);
            // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
            mockMvc.perform(post(url).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                            // 设置本次请求 JSON 载荷。
                            .content(eventBody("TRANSIT", Instant.parse("2026-10-30T08:09:10.122999999Z"),
                                    // 传入本分支使用的固定文本说明或测试载荷片段。
                                    "Precision depot", "Earlier synthetic event", true)))
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(status().isUnprocessableEntity())
                    // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                    .andExpect(jsonPath("$.code").value("ERR-007"));
            // 断言统计发货单物流事件条数，验证新增重放和回滚效果所得结果符合本场景期望。
            assertThat(eventCount(shipment)).isEqualTo(3);
            // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
            assertThat(jdbcTemplate.queryForObject(
                    // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                    "SELECT COUNT(*) FROM mall_shipment_event WHERE shipment_id = ? AND source = ?",
                    // 将该统计查询结果读成整数并断言其等于预期条数，核对认领发货或库存事实。
                    Integer.class, shipment, mockLogistics ? "MOCK_LOGISTICS" : "MALL")).isEqualTo(3);
        }
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证并发提交同毫秒不同小数尾数的事件只保存一条。
    void concurrentSubMillisecondVariantsReplayOneStoredEvent() throws Exception {
        // 准备admin：为真实认证链路生成签名测试访问令牌所得结果。
        String admin = signedBearer(ADMIN_ID);
        // 逐项处理同时覆盖普通物流与模拟物流的真假模式数组，每次取出一个是否使用模拟物流授权路径。
        for (boolean mockLogistics : new boolean[] {false, true}) {
            // 准备发货单数据：使用真实签名测试令牌提交认领请求所得结果。
            long shipment = signedClaim(mockLogistics ? ORDER_THREE_ID : ORDER_ONE_ID,
                    // 按调用顺序传入按“是否使用模拟物流授权路径”选择测试仓库二编号或测试仓库一编号、admin。
                    mockLogistics ? WAREHOUSE_TWO_ID : WAREHOUSE_ONE_ID, admin);
            // 准备url：按“是否使用模拟物流授权路径”选择生成指定发货单模拟物流事件接口地址所得结果或生成指定发货单普通物流事件接口地址所得结果。
            String url = mockLogistics ? mockEventUrl(shipment) : eventUrl(shipment);
            // 创建准备门闩，等待所有并发请求到达测试边界。
            CountDownLatch ready = new CountDownLatch(2);
            // 创建起跑门闩，用于同时放行已经准备好的并发请求。
            CountDownLatch start = new CountDownLatch(1);
            // 准备executor：创建固定线程数的测试线程池用于并发请求所得结果。
            ExecutorService executor = Executors.newFixedThreadPool(2);
            // 在此范围处理可能抛错的测试请求或数据库操作，异常由后续分支统一转换或保留。
            try {
                // 初始化并发测试请求任务列表，用于按顺序收集本次数据。
                List<Future<org.springframework.test.web.servlet.MvcResult>> requests = new java.util.ArrayList<>();
                // 逐项处理构造当前测试声明的值或参数组合所得结果，每次取出一个可空的数据库时间戳。
                for (String timestamp : List.of("2026-10-30T08:09:10.123100001Z", "2026-10-30T08:09:10.123900009Z")) {
                    // 准备接口响应正文：构造物流事件的测试 JSON 载荷所得结果。
                    String body = eventBody("PICKED", Instant.parse(timestamp), "Concurrent precision depot",
                            // 传入本分支使用的固定文本说明或测试载荷片段。
                            "Synthetic concurrent precision event", true);
                    // 向并发测试请求任务列表收集提交到并发测试线程池的请求任务。
                    requests.add(executor.submit(() -> {
                        // 让当前请求到达同步边界，通知或放行其他并发请求。
                        ready.countDown();
                        // 当不满足“由当前规格批次起始位置组成的当前调用数据”时处理此分支。
                        if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
                            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
                            throw new IllegalStateException("Synthetic event start timed out.");
                        }
                        // 返回由模拟 HTTP 测试入口、当前订单仓库分组头组成的当前调用数据。
                        return mockMvc.perform(post(url).header("Authorization", admin)
                                // 指定本次请求正文按 JSON 类型处理。
                                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
                    }));
                }
                // 断言由预览是否可用于下单组成的当前调用数据符合本场景期望。
                assertThat(ready.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                // 让当前请求到达同步边界，通知或放行其他并发请求。
                start.countDown();
                // 准备第一个请求返回的结果：从并发测试请求任务列表按当前明细或编号读取的值。
                var first = requests.get(0).get(10, java.util.concurrent.TimeUnit.SECONDS);
                // 准备第二个请求返回的结果：从并发测试请求任务列表按当前明细或编号读取的值。
                var second = requests.get(1).get(10, java.util.concurrent.TimeUnit.SECONDS);
                // 断言构造当前测试声明的值或参数组合所得结果符合本场景期望。
                assertThat(List.of(first.getResponse().getStatus(), second.getResponse().getStatus()))
                        // 断言结果包含且仅包含指定元素。
                        .containsExactlyInAnyOrder(201, 200);
                // 准备firstData：把规格 JSON 解析为便于遍历的节点树所得结果。
                var firstData = objectMapper.readTree(first.getResponse().getContentAsString()).path("data");
                // 准备secondData：把规格 JSON 解析为便于遍历的节点树所得结果。
                var secondData = objectMapper.readTree(second.getResponse().getContentAsString()).path("data");
                // 断言从测试 JSON 响应读取声明的字段节点所得结果符合本场景期望。
                assertThat(firstData.path("eventId").asText()).isEqualTo(secondData.path("eventId").asText());
                // 断言构造当前测试声明的值或参数组合所得结果符合本场景期望。
                assertThat(List.of(firstData.path("replayed").asBoolean(), secondData.path("replayed").asBoolean()))
                        // 断言结果包含且仅包含指定元素。
                        .containsExactlyInAnyOrder(false, true);
                // 准备stored：按 ISO-8601 文本解析的固定 UTC 时刻。
                Instant stored = Instant.parse("2026-10-30T08:09:10.123Z");
                // 断言从测试 JSON 响应读取声明的字段节点所得结果符合本场景期望。
                assertThat(Instant.parse(firstData.path("eventTime").asText())).isEqualTo(stored);
                // 断言从测试 JSON 响应读取声明的字段节点所得结果符合本场景期望。
                assertThat(Instant.parse(secondData.path("eventTime").asText())).isEqualTo(stored);
                // 断言读取最新持久化事件时间，核验数据库毫秒精度所得结果符合本场景期望。
                assertThat(latestEventTime(shipment)).isEqualTo(stored);
                // 断言统计发货单物流事件条数，验证新增重放和回滚效果所得结果符合本场景期望。
                assertThat(eventCount(shipment)).isEqualTo(1);
            // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
            } finally {
                // 让当前请求到达同步边界，通知或放行其他并发请求。
                start.countDown();
                // 按原有测试逻辑停止线程池，避免测试线程残留。
                executor.shutdownNow();
            }
        }
    }

    // 提交带指定时间精度的事件请求并返回结果。
    private com.fasterxml.jackson.databind.JsonNode precisionEvent(String url, String bearer,
            // 按调用顺序传入接口响应正文、expectedStatus、是否重放此前的处理结果、由本测试期望的毫秒事件时间组成的当前调用数据。
            String body, int expectedStatus, boolean replayed, Instant expectedTime) throws Exception {
        // 准备接口响应数据：由模拟 HTTP 测试入口、当前订单仓库分组头组成的当前调用数据。
        var response = mockMvc.perform(post(url).header("Authorization", bearer)
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().is(expectedStatus))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.replayed").value(replayed)).andReturn();
        // 准备data：把规格 JSON 解析为便于遍历的节点树所得结果。
        var data = objectMapper.readTree(response.getResponse().getContentAsString()).path("data");
        // 断言从测试 JSON 响应读取声明的字段节点所得结果符合本场景期望。
        assertThat(Instant.parse(data.path("eventTime").asText())).isEqualTo(expectedTime);
        // 返回data。
        return data;
    }

    // 构造物流事件的测试 JSON 载荷。
    private String eventBody(
            // 声明物流事件类型。
            String eventType,
            // 声明物流事件发生时间。
            Instant eventTime,
            // 声明物流事件发生地点。
            String location,
            // 声明业务补充说明。
            String description,
            // 声明物流事件是否向顾客展示。
            boolean visibleToUser) throws Exception {
        // 返回将业务字段序列化为 JSON 文本供快照或事件保存所得结果。
        return objectMapper.writeValueAsString(Map.of(
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "eventType", eventType,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "eventTime", eventTime.toString(),
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "location", location == null ? "" : location,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "description", description,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "visibleToUser", visibleToUser));
    }

    // 读取最新持久化事件时间，核验数据库毫秒精度。
    private Instant latestEventTime(long shipmentId) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        return jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT MAX(event_time) FROM mall_shipment_event WHERE shipment_id = ?",
                // 按调用顺序传入Timestamp 类型标记、由发货单编号组成的当前调用数据。
                Timestamp.class, shipmentId).toInstant();
    }

    // 构造带版本承运商和运单号的发货测试载荷。
    private String shippingBody(String trackingNo, int version) throws Exception {
        // 返回将业务字段序列化为 JSON 文本供快照或事件保存所得结果。
        return objectMapper.writeValueAsString(Map.of(
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "carrierCode", "SF",
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "carrierName", "顺丰速运",
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "trackingNo", trackingNo,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "version", version));
    }

    // 声明返回模拟 HTTP 请求身份处理器的方法类型。
    private org.springframework.security.test.web.servlet.request
            // 构造带管理员角色和测试权限的请求身份。
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor platformAdministrator() {
        // 返回验证jwt所得结果。
        return jwt()
                // 将测试身份的用户编号放入令牌 subject 声明。
                .jwt(token -> token.subject(Long.toString(ADMIN_ID)))
                // 为测试令牌声明角色和权限；是否可操作仍由服务实时数据库复验决定。
                .authorities(
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"),
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("fulfillment:manage"),
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("order:read-authorized"));
    }

    // 声明返回模拟 HTTP 请求身份处理器的方法类型。
    private org.springframework.security.test.web.servlet.request
            // 为模拟 HTTP 请求设置顾客身份与声明权限。
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor customer() {
        // 返回验证jwt所得结果。
        return jwt()
                // 将测试身份的用户编号放入令牌 subject 声明。
                .jwt(token -> token.subject(Long.toString(CUSTOMER_ID)))
                // 为测试令牌声明角色和权限；是否可操作仍由服务实时数据库复验决定。
                .authorities(
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        // 在此参数位置构造赋给测试登录身份的一项角色或权限声明。
                        new SimpleGrantedAuthority("order:read-own"));
    }

    // 写入该集成场景需要的用户权限仓库商品库存和订单样本。
    private void insertFixtures() {
        // 在当前参数位置传入插入集成测试所需的用户角色授权和商品规格样本所得结果。
        insertUsersAndCatalog();
        // 在当前参数位置传入插入集成测试的启用仓库及账号仓库分配所得结果。
        insertWarehouses();
        // 在当前参数位置传入插入各仓库规格的现存和预占数量样本所得结果。
        insertInventories();
        // 写入待支付订单主记录及幂等请求摘要。
        insertOrder(
                // 按调用顺序传入测试订单一编号、固定文本“FQ-ORDER-1”、支付成功等待仓库处理、固定文本“2026-10-02T10:00:00Z”、100 这一固定数值。
                ORDER_ONE_ID, "FQ-ORDER-1", "PAID", "2026-10-02T10:00:00Z", 100);
        // 写入待支付订单主记录及幂等请求摘要。
        insertOrder(
                // 按调用顺序传入测试订单二编号、固定文本“FQ-ORDER-2”、仓库已认领并正在拣货、固定文本“2026-10-02T11:00:00Z”、20 这一固定数值。
                ORDER_TWO_ID, "FQ-ORDER-2", "PICKING", "2026-10-02T11:00:00Z", 20);
        // 写入待支付订单主记录及幂等请求摘要。
        insertOrder(
                // 按调用顺序传入测试订单三编号、固定文本“FQ-ORDER-3”、支付成功等待仓库处理、固定文本“2026-10-02T12:00:00Z”、60 这一固定数值。
                ORDER_THREE_ID, "FQ-ORDER-3", "PAID", "2026-10-02T12:00:00Z", 60);

        // 在当前参数位置传入写入测试订单的收货密文快照所得结果。
        insertAddress(ORDER_ONE_ID, 50, "李小明", "13800138000", "科技园88号8栋");
        // 在当前参数位置传入写入测试订单的收货密文快照所得结果。
        insertAddress(ORDER_TWO_ID, 51, "王小红", "13900139000", "创新路66号");
        // 在当前参数位置传入写入测试订单的收货密文快照所得结果。
        insertAddress(ORDER_THREE_ID, 52, "赵小刚", "13700137000", "软件园99号");

        // 保存本次售后涉及的订单明细数量与金额。
        insertItem(40, ORDER_ONE_ID, SKU_ONE_ID, "FQ-SKU-1", "Queue item one", 20, 2);
        // 保存本次售后涉及的订单明细数量与金额。
        insertItem(41, ORDER_ONE_ID, SKU_TWO_ID, "FQ-SKU-2", "Queue item two", 60, 1);
        // 保存本次售后涉及的订单明细数量与金额。
        insertItem(42, ORDER_TWO_ID, SKU_ONE_ID, "FQ-SKU-1", "Queue item one", 20, 1);
        // 保存本次售后涉及的订单明细数量与金额。
        insertItem(43, ORDER_THREE_ID, SKU_TWO_ID, "FQ-SKU-2", "Queue item two", 60, 1);

        // 在当前参数位置传入写入订单按仓库规格预占库存的测试流水所得结果。
        insertReserveLog(60, ORDER_ONE_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID, 2, "fq-reserve-1");
        // 在当前参数位置传入写入订单按仓库规格预占库存的测试流水所得结果。
        insertReserveLog(61, ORDER_ONE_ID, WAREHOUSE_TWO_ID, SKU_TWO_ID, 1, "fq-reserve-2");
        // 在当前参数位置传入写入订单按仓库规格预占库存的测试流水所得结果。
        insertReserveLog(62, ORDER_TWO_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID, 1, "fq-reserve-3");
        // 在当前参数位置传入写入订单按仓库规格预占库存的测试流水所得结果。
        insertReserveLog(63, ORDER_THREE_ID, WAREHOUSE_TWO_ID, SKU_TWO_ID, 1, "fq-reserve-4");
    }

    // 插入集成测试所需的用户角色授权和商品规格样本。
    private void insertUsersAndCatalog() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES
                  (?, 'fulfillment_queue_operator', '$2a$12$test-only-unused-hash', 'Operator', 'ACTIVE'),
                  (?, 'fulfillment_queue_viewer', '$2a$12$test-only-unused-hash', 'Viewer', 'ACTIVE'),
                  (?, 'fulfillment_queue_admin', '$2a$12$test-only-unused-hash', 'Admin', 'ACTIVE'),
                  (?, 'fulfillment_queue_customer', '$2a$12$test-only-unused-hash', 'Customer', 'ACTIVE')
                """, OPERATOR_ID, VIEWER_ID, ADMIN_ID, CUSTOMER_ID);
        // 逐项处理构造当前测试声明的值或参数组合所得结果，每次取出一个role。
        for (var role : Map.of(CUSTOMER_ID, "CUSTOMER", VIEWER_ID, "CUSTOMER",
                // 按调用顺序传入测试员工编号、固定文本“FULFILLMENT_OPERATOR”、测试管理员编号、逐个取得映射中的业务键与对应数量所得结果。
                OPERATOR_ID, "FULFILLMENT_OPERATOR", ADMIN_ID, "PLATFORM_ADMIN").entrySet()) {
            // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
            jdbcTemplate.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = ?", role.getKey(), role.getValue());
        }
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：商品分类表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, status)
                VALUES (?, NULL, 'TEST_FULFILLMENT_QUEUE', 'Queue root', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：商品表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-FQ-PRODUCT', ?, 'Queue product', 'ON_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, ADMIN_ID, ADMIN_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：规格商品表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status)
                VALUES
                  (?, ?, 'FQ-SKU-1', JSON_OBJECT('color', 'black'),
                   UNHEX(SHA2('fq-sku-1', 256)), 20.00, 'ENABLED'),
                  (?, ?, 'FQ-SKU-2', JSON_OBJECT('color', 'white'),
                   UNHEX(SHA2('fq-sku-2', 256)), 60.00, 'ENABLED')
                """, SKU_ONE_ID, PRODUCT_ID, SKU_TWO_ID, PRODUCT_ID);
    }

    // 插入集成测试的启用仓库及账号仓库分配。
    private void insertWarehouses() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：仓库表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES
                  (?, 'FQ-WH-A', 'Queue warehouse A', 'ENABLED'),
                  (?, 'FQ-WH-B', 'Queue warehouse B', 'ENABLED')
                """, WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户仓库分配表；问号参数由调用处按顺序绑定。
        // 普通账号仅匹配其当前分配的仓库。
        jdbcTemplate.update("""
                INSERT INTO sys_user_warehouse (user_id, warehouse_id, assigned_by)
                VALUES (?, ?, ?)
                """, OPERATOR_ID, WAREHOUSE_ONE_ID, ADMIN_ID);
    }

    // 插入各仓库规格的现存和预占数量样本。
    private void insertInventories() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：库存余额表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version)
                VALUES
                  (?, ?, ?, 10, 3, 0),
                  (?, ?, ?, 10, 2, 0)
                """, INVENTORY_ONE_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID,
                // 按调用顺序传入测试库存二编号、测试仓库二编号、测试规格二编号。
                INVENTORY_TWO_ID, WAREHOUSE_TWO_ID, SKU_TWO_ID);
    }

    // 插入指定状态和版本的测试订单及其关联数据。
    private void insertOrder(
            // 按调用顺序传入订单编号、订单业务号、当前状态、支付成功时间、金额。
            long orderId, String orderNo, String status, String paidAt, int amount) {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：订单主表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_order
                  (id, order_no, user_id, status, subtotal, discount_amount,
                   shipping_fee, payable_amount, paid_amount, idempotency_key,
                   request_hash, preview_token_hash, source, paid_at, version)
                VALUES (?, ?, ?, ?, ?, 0.00, 0.00, ?, ?, ?,
                        UNHEX(SHA2(?, 256)), UNHEX(SHA2(CONCAT(?, '-preview'), 256)),
                        'WEB', ?, 2)
                """,
                // 按调用顺序传入订单编号、订单业务号、测试顾客编号、当前状态、金额、金额、金额。
                orderId, orderNo, CUSTOMER_ID, status, amount, amount, amount,
                // 将业务对象映射为接口传输结构。
                "fq-key-" + orderId, orderNo, orderNo, Timestamp.from(Instant.parse(paidAt)));
    }

    // 写入测试订单的收货密文快照。
    private void insertAddress(
            // 按调用顺序传入订单编号、测试样本编号后缀、收货人显示值、联系电话显示值、详细地址显示值。
            long orderId, long suffix, String receiver, String phone, String detail) {
        // 准备protectedAddress：由地址快照解密和脱敏服务组成的当前调用数据。
        var protectedAddress = userAddressService.protectAddressSnapshot(
                // 按调用顺序传入收货人显示值、联系电话显示值、详细地址显示值。
                receiver, phone, detail);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：订单地址快照表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_order_address
                  (id, order_id, receiver_cipher, phone_cipher, phone_hash,
                   province_code, city_code, district_code, detail_cipher, snapshot_hash)
                VALUES (?, ?, ?, ?, UNHEX(SHA2(?, 256)),
                        '440000', '440300', '440305', ?, UNHEX(SHA2(?, 256)))
                """,
                // 由测试数据专用编号段和样本后缀组成唯一记录编号，避免与其他样本碰撞。
                9_829_100_000_000_000L + suffix,
                // 在当前参数位置传入订单编号。
                orderId,
                // 返回收货人密文字节副本以保护快照。
                protectedAddress.receiverCipher(),
                // 返回联系电话密文字节副本以保护快照。
                protectedAddress.phoneCipher(),
                // 在当前参数位置传入联系电话显示值。
                phone,
                // 返回详细地址密文字节副本以保护快照。
                protectedAddress.detailCipher(),
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "snapshot-" + orderId);
    }

    // 写入测试订单的商品明细快照。
    private void insertItem(
            // 声明测试样本编号后缀。
            long suffix,
            // 声明订单编号。
            long orderId,
            // 声明规格商品编号。
            long skuId,
            // 声明规格编码。
            String skuCode,
            // 声明商品标题。
            String title,
            // 声明下单单价。
            int unitPrice,
            // 声明本行商品数量。
            int quantity) {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：订单商品明细表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_order_item
                  (id, order_id, product_id, sku_id, product_no_snapshot,
                   sku_code_snapshot, title_snapshot, spec_snapshot, unit_price,
                   quantity, discount_amount, line_amount)
                VALUES (?, ?, ?, ?, 'TEST-FQ-PRODUCT', ?, ?,
                        JSON_OBJECT('color', 'test'), ?, ?, 0.00, ?)
                """,
                // 由测试数据专用编号段和样本后缀组成唯一记录编号，避免与其他样本碰撞。
                9_829_100_000_000_000L + suffix,
                // 按调用顺序传入订单编号、测试商品编号、规格商品编号、规格编码、商品标题。
                orderId, PRODUCT_ID, skuId, skuCode, title,
                // 按调用顺序传入下单单价、本行商品数量、下单单价乘本行商品数量。
                unitPrice, quantity, unitPrice * quantity);
    }

    // 写入订单按仓库规格预占库存的测试流水。
    private void insertReserveLog(
            // 声明测试样本编号后缀。
            long suffix,
            // 声明订单编号。
            long orderId,
            // 声明仓库编号。
            long warehouseId,
            // 声明规格商品编号。
            long skuId,
            // 声明本行商品数量。
            int quantity,
            // 声明本次使用的键值。
            String key) {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：库存变更流水表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'RESERVE', ?, 0, ?, 10, 10, 0, ?,
                        'Queue fixture reservation', ?, '01K6HT00000000000000000000')
                """,
                // 由测试数据专用编号段和样本后缀组成唯一记录编号，避免与其他样本碰撞。
                9_829_100_000_000_000L + suffix,
                // 按调用顺序传入仓库编号、规格商品编号、订单编号、本次使用的键值、本行商品数量、本行商品数量、测试顾客编号。
                warehouseId, skuId, orderId, key, quantity, quantity, CUSTOMER_ID);
    }

    // 按外键依赖顺序清理本测试写入的样本数据；这是原有测试清理方法。
    private void deleteFixtures() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_payment WHERE order_id IN (?, ?, ?)", ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 查询：物流事件表、发货单表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                DELETE e FROM mall_shipment_event e
                JOIN mall_shipment s ON s.id = e.shipment_id
                WHERE s.order_id IN (?, ?, ?)
                """, ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 查询：发货商品明细表、发货单表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                DELETE si FROM mall_shipment_item si
                JOIN mall_shipment s ON s.id = si.shipment_id
                WHERE s.order_id IN (?, ?, ?)
                """, ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_shipment WHERE order_id IN (?, ?, ?)",
                // 按调用顺序传入测试订单一编号、测试订单二编号、测试订单三编号。
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_inventory_log WHERE order_id IN (?, ?, ?)",
                // 按调用顺序传入测试订单一编号、测试订单二编号、测试订单三编号。
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_order_status_log WHERE order_id IN (?, ?, ?)",
                // 按调用顺序传入测试订单一编号、测试订单二编号、测试订单三编号。
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_order_item WHERE order_id IN (?, ?, ?)",
                // 按调用顺序传入测试订单一编号、测试订单二编号、测试订单三编号。
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_order_address WHERE order_id IN (?, ?, ?)",
                // 按调用顺序传入测试订单一编号、测试订单二编号、测试订单三编号。
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_order WHERE id IN (?, ?, ?)",
                // 按调用顺序传入测试订单一编号、测试订单二编号、测试订单三编号。
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM sys_user_warehouse WHERE user_id IN (?, ?, ?, ?)", OPERATOR_ID, VIEWER_ID, ADMIN_ID, CUSTOMER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id IN (?, ?)",
                // 按调用顺序传入测试库存一编号、测试库存二编号。
                INVENTORY_ONE_ID, INVENTORY_TWO_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id IN (?, ?)",
                // 按调用顺序传入测试仓库一编号、测试仓库二编号。
                WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id IN (?, ?)", SKU_ONE_ID, SKU_TWO_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?, ?, ?)",
                // 按调用顺序传入测试员工编号、VIEWER_ID、测试管理员编号、测试顾客编号。
                OPERATOR_ID, VIEWER_ID, ADMIN_ID, CUSTOMER_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?, ?, ?)",
                // 按调用顺序传入测试员工编号、VIEWER_ID、测试管理员编号、测试顾客编号。
                OPERATOR_ID, VIEWER_ID, ADMIN_ID, CUSTOMER_ID);
    }

    // 把测试字节转成 Base64 文本用于组装固定测试密钥。
    private static String base64(String value) {
        // 返回将字节编码为字符串供凭证或测试配置使用所得结果。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
