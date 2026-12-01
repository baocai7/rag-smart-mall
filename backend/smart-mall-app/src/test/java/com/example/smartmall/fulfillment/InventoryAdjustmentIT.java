// 本文件属于履约模块的测试或模块根包。
package com.example.smartmall.fulfillment;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 jwt 构造测试请求的登录身份。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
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
// 引入 MediaType，供本文件的业务数据访问或测试协作使用。
import org.springframework.http.MediaType;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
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
// 验证 InventoryAdjustment 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class InventoryAdjustmentIT {

    // 准备测试员工编号：9_829_000_000_000_001L 这一固定数值。
    private static final long OPERATOR_ID = 9_829_000_000_000_001L;
    // 准备测试管理员编号：9_829_000_000_000_002L 这一固定数值。
    private static final long ADMIN_ID = 9_829_000_000_000_002L;
    // 准备测试分类编号：9_829_000_000_000_010L 这一固定数值。
    private static final long CATEGORY_ID = 9_829_000_000_000_010L;
    // 准备测试商品编号：9_829_000_000_000_011L 这一固定数值。
    private static final long PRODUCT_ID = 9_829_000_000_000_011L;
    // 准备测试规格编号：9_829_000_000_000_012L 这一固定数值。
    private static final long SKU_ID = 9_829_000_000_000_012L;
    // 准备测试仓库一编号：9_829_000_000_000_020L 这一固定数值。
    private static final long WAREHOUSE_ONE_ID = 9_829_000_000_000_020L;
    // 准备测试仓库二编号：9_829_000_000_000_021L 这一固定数值。
    private static final long WAREHOUSE_TWO_ID = 9_829_000_000_000_021L;
    // 准备测试库存一编号：9_829_000_000_000_030L 这一固定数值。
    private static final long INVENTORY_ONE_ID = 9_829_000_000_000_030L;
    // 准备测试库存二编号：9_829_000_000_000_031L 这一固定数值。
    private static final long INVENTORY_TWO_ID = 9_829_000_000_000_031L;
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
            .withDatabaseName("smart_mall_inventory_adjustment_it")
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
    // 验证库存调整要求认证权限及目标仓库范围均满足。
    void requiresAuthenticationPermissionAndWarehouseScope() throws Exception {
        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-auth", 3, 4, "Cycle count"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isUnauthorized());

        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-no-permission", 3, 4, "Cycle count")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isForbidden());

        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_TWO_ID, "adjust-other-warehouse", 3, 2, "Cycle count")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isNotFound())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证库存调整幂等重放仍要求当前仓库访问权限。
    void replayStillRequiresCurrentWarehouseAccess() throws Exception {
        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-revoked", 1, 4, "Cycle count")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk());

        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM sys_user_warehouse WHERE user_id = ?", OPERATOR_ID);

        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-revoked", 1, 4, "Cycle count")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isNotFound())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 断言读取测试库存当前数量，用于比较调整前后结果所得结果符合本场景期望。
        assertThat(quantity("on_hand_qty", INVENTORY_ONE_ID)).isEqualTo(21);
        // 断言统计库存调整流水条数，验证幂等与事务回滚所得结果符合本场景期望。
        assertThat(adjustmentLogCount("adjust-revoked")).isEqualTo(1);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证库存调整校验乐观版本并保存前后数量流水。
    void adjustsOnHandWithOptimisticVersionAndWritesLedger() throws Exception {
        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-success", -3, 4, "Damaged units")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(header().string("Idempotent-Replayed", "false"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.inventoryId")
                        // 核验 JSON 字段的预期值。
                        .value(Long.toString(INVENTORY_ONE_ID)))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.deltaOnHand").value(-3))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.beforeOnHand").value(20))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.afterOnHand").value(17))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.reservedQuantity").value(5))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.version").value(5))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.actorUserId").value(Long.toString(OPERATOR_ID)));

        // 断言读取测试库存当前数量，用于比较调整前后结果所得结果符合本场景期望。
        assertThat(quantity("on_hand_qty", INVENTORY_ONE_ID)).isEqualTo(17);
        // 断言读取测试库存当前数量，用于比较调整前后结果所得结果符合本场景期望。
        assertThat(quantity("reserved_qty", INVENTORY_ONE_ID)).isEqualTo(5);
        // 断言读取测试库存当前数量，用于比较调整前后结果所得结果符合本场景期望。
        assertThat(quantity("version", INVENTORY_ONE_ID)).isEqualTo(5);
        // 断言统计库存调整流水条数，验证幂等与事务回滚所得结果符合本场景期望。
        assertThat(adjustmentLogCount("adjust-success")).isEqualTo(1);
        // 断言参数化 SQL 返回的单值查询结果符合本场景期望。
        // SQL 查询：库存变更流水表；问号参数由调用处按顺序绑定。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT request_hash IS NOT NULL AND before_version = 4 AND after_version = 5
                FROM mall_inventory_log WHERE idempotency_key = ?
                """, Boolean.class, "adjust-success")).isTrue();
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证同请求幂等重放，不同载荷复用键时报告冲突。
    void replaysSameRequestAndRejectsKeyReuseWithDifferentPayload() throws Exception {
        // 准备第一个请求返回的结果：校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放所得结果。
        var first = adjust(INVENTORY_ONE_ID, "adjust-replay", 2, 4, "Count correction")
                // 为本次测试请求附加身份或请求处理器。
                .with(fulfillmentOperator());
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(first)
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(header().string("Idempotent-Replayed", "false"));

        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-replay", 2, 4, "Count correction")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(header().string("Idempotent-Replayed", "true"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.afterOnHand").value(22))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.version").value(5));

        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-replay", 3, 4, "Count correction")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isConflict())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言读取测试库存当前数量，用于比较调整前后结果所得结果符合本场景期望。
        assertThat(quantity("on_hand_qty", INVENTORY_ONE_ID)).isEqualTo(22);
        // 断言统计库存调整流水条数，验证幂等与事务回滚所得结果符合本场景期望。
        assertThat(adjustmentLogCount("adjust-replay")).isEqualTo(1);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证过期版本或调整后低于预占量时拒绝且不留下部分写入。
    void rejectsStaleVersionAndQuantityBelowReservedWithoutPartialWrite() throws Exception {
        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-stale", 1, 3, "Stale request")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isConflict())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-negative", -16, 4, "Invalid shrink")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isUnprocessableEntity())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-007"));

        // 断言读取测试库存当前数量，用于比较调整前后结果所得结果符合本场景期望。
        assertThat(quantity("on_hand_qty", INVENTORY_ONE_ID)).isEqualTo(20);
        // 断言读取测试库存当前数量，用于比较调整前后结果所得结果符合本场景期望。
        assertThat(quantity("version", INVENTORY_ONE_ID)).isEqualTo(4);
        // 断言统计库存调整流水条数，验证幂等与事务回滚所得结果符合本场景期望。
        assertThat(adjustmentLogCount("adjust-stale")).isZero();
        // 断言统计库存调整流水条数，验证幂等与事务回滚所得结果符合本场景期望。
        assertThat(adjustmentLogCount("adjust-negative")).isZero();
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证校验必填字段并允许数据库管理员操作全仓范围。
    void validatesRequiredFieldsAndAllowsAdministratorGlobalScope() throws Exception {
        // 通过模拟 HTTP 入口发起请求，验证认证控制器服务与数据库的协作。
        mockMvc.perform(post("/api/v1/admin/inventory/{inventoryId}/adjustments", INVENTORY_ONE_ID)
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator())
                        // 指定本次请求正文按 JSON 类型处理。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求 JSON 载荷。
                        .content("{\"deltaOnHand\":1,\"version\":4,\"reason\":\"Count\"}"))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_ONE_ID, "adjust-no-reason", 1, 4, "   ")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(fulfillmentOperator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isBadRequest())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
        mockMvc.perform(adjust(INVENTORY_TWO_ID, "adjust-admin", 5, 2, "Admin count")
                        // 为本次测试请求附加身份或请求处理器。
                        .with(platformAdministrator()))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(status().isOk())
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.afterOnHand").value(15))
                // 断言模拟 HTTP 响应的状态头或 JSON 字段。
                .andExpect(jsonPath("$.data.version").value(3));
    }

    // 验证调整库存。
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder adjust(
            // 声明库存余额编号。
            long inventoryId,
            // 声明本次使用的键值。
            String key,
            // 声明本次库存增减值。
            int delta,
            // 声明数据版本号。
            int version,
            // 声明本次操作原因。
            String reason) {
        // 返回执行测试 POST 请求并返回响应供断言所得结果。
        return post("/api/v1/admin/inventory/{inventoryId}/adjustments", inventoryId)
                // 附加幂等重放标记或本次请求需要的 HTTP 头。
                .header("Idempotency-Key", key)
                // 指定本次请求正文按 JSON 类型处理。
                .contentType(MediaType.APPLICATION_JSON)
                // 设置本次请求 JSON 载荷。
                // SQL 查询：拼接当前查询所需的条件或选择列；问号参数由调用处按顺序绑定。
                .content("""
                        {"deltaOnHand":%d,"version":%d,"reason":"%s"}
                        """.formatted(delta, version, reason));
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
                        new SimpleGrantedAuthority("inventory:manage"));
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
                        new SimpleGrantedAuthority("inventory:manage"));
    }

    // 读取测试库存当前数量，用于比较调整前后结果。
    private int quantity(String column, long inventoryId) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        return jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT " + column + " FROM mall_inventory WHERE id = ?",
                // 在当前参数位置传入Integer 类型标记。
                Integer.class,
                // 在当前参数位置传入库存余额编号。
                inventoryId);
    }

    // 统计库存调整流水条数，验证幂等与事务回滚。
    private int adjustmentLogCount(String key) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：库存变更流水表；问号参数由调用处按顺序绑定。
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE idempotency_key = ? AND biz_type = 'ADJUST'
                """, Integer.class, key);
    }

    // 写入该集成场景需要的用户权限仓库商品库存和订单样本。
    private void insertFixtures() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES
                  (?, 'adjustment_operator', '$2a$12$test-only-unused-hash',
                   'Adjustment operator', 'ACTIVE'),
                  (?, 'adjustment_admin', '$2a$12$test-only-unused-hash',
                   'Adjustment admin', 'ACTIVE')
                """, OPERATOR_ID, ADMIN_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户角色关联表、角色表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'FULFILLMENT_OPERATOR'
                """, OPERATOR_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户角色关联表、角色表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id)
                SELECT ?, id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN'
                """, ADMIN_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：商品分类表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, status)
                VALUES (?, NULL, 'TEST_ADJUSTMENT_ROOT', 'Adjustment root', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：商品表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-ADJUSTMENT-PRODUCT', ?, 'Adjustment product',
                        'ON_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, ADMIN_ID, ADMIN_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：规格商品表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status)
                VALUES (?, ?, 'TEST-ADJUSTMENT-SKU', JSON_OBJECT(),
                        UNHEX(SHA2('adjustment-sku', 256)), 99.00, 'ENABLED')
                """, SKU_ID, PRODUCT_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：仓库表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES
                  (?, 'TEST-ADJUST-WH-A', 'Adjustment warehouse A', 'ENABLED'),
                  (?, 'TEST-ADJUST-WH-B', 'Adjustment warehouse B', 'ENABLED')
                """, WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：用户仓库分配表；问号参数由调用处按顺序绑定。
        // 普通账号仅匹配其当前分配的仓库。
        jdbcTemplate.update("""
                INSERT INTO sys_user_warehouse (user_id, warehouse_id, assigned_by)
                VALUES (?, ?, ?)
                """, OPERATOR_ID, WAREHOUSE_ONE_ID, ADMIN_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：库存余额表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version)
                VALUES
                  (?, ?, ?, 20, 5, 4),
                  (?, ?, ?, 10, 2, 2)
                """,
                // 按调用顺序传入测试库存一编号、测试仓库一编号、测试规格编号。
                INVENTORY_ONE_ID, WAREHOUSE_ONE_ID, SKU_ID,
                // 按调用顺序传入测试库存二编号、测试仓库二编号、测试规格编号。
                INVENTORY_TWO_ID, WAREHOUSE_TWO_ID, SKU_ID);
    }

    // 按外键依赖顺序清理本测试写入的样本数据；这是原有测试清理方法。
    private void deleteFixtures() {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 删除：库存变更流水表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                DELETE FROM mall_inventory_log
                WHERE warehouse_id IN (?, ?) AND sku_id = ?
                """, WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID, SKU_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id IN (?, ?)",
                // 按调用顺序传入测试库存一编号、测试库存二编号。
                INVENTORY_ONE_ID, INVENTORY_TWO_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM sys_user_warehouse WHERE user_id = ?", OPERATOR_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id IN (?, ?)",
                // 按调用顺序传入测试仓库一编号、测试仓库二编号。
                WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id = ?", SKU_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)",
                // 按调用顺序传入测试员工编号、测试管理员编号。
                OPERATOR_ID, ADMIN_ID);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?)", OPERATOR_ID, ADMIN_ID);
    }

    // 把测试字节转成 Base64 文本用于组装固定测试密钥。
    private static String base64(String value) {
        // 返回将字节编码为字符串供凭证或测试配置使用所得结果。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
