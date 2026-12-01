package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 匹配 Mockito 调用参数，使故障探针覆盖目标服务调用。
import static org.mockito.ArgumentMatchers.any;
// 在真实方法边界插入撤权或故障逻辑，验证并发授权与回滚。
import static org.mockito.Mockito.doAnswer;
// 引入 doCallRealMethod，为本场景提供断言或故障探针支持。
import static org.mockito.Mockito.doCallRealMethod;

// 引入 RbacCache 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.auth.domain.RbacCache;
// 引入 InventoryAdjustment 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.fulfillment.domain.InventoryAdjustment;
// 引入 JdbcInventoryAdjustmentRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.fulfillment.infrastructure.JdbcInventoryAdjustmentRepository;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 按字段读取响应 JSON，避免把接口载荷转换成生产 DTO。
import com.fasterxml.jackson.databind.JsonNode;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 HikariDataSource，为本场景提供所需的运行或测试能力。
import com.zaxxer.hikari.HikariDataSource;
// 构造指向随机端口的本地 HTTP 地址。
import java.net.URI;
// 通过真实 HTTP 连接调用被测应用或模拟服务商。
import java.net.http.HttpClient;
// 构建请求方法、请求头、正文及超时。
import java.net.http.HttpRequest;
// 读取 HTTP 状态、响应头和正文。
import java.net.http.HttpResponse;
// 创建报告目录或读写测试夹具文件。
import java.nio.file.Files;
// 表达测试报告、夹具或产物的文件路径。
import java.nio.file.Path;
// 引入 StandardOpenOption，为本场景提供所需的运行或测试能力。
import java.nio.file.StandardOpenOption;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 记录 UTC 时间点和校验报告生成时间。
import java.time.Instant;
// 保存有序请求、消息或断言数据。
import java.util.ArrayList;
// 引入 Collections，为本场景提供所需的运行或测试能力。
import java.util.Collections;
// 引入 HashSet，为本场景提供所需的运行或测试能力。
import java.util.HashSet;
// 按插入顺序保存请求字段与报告事实。
import java.util.LinkedHashMap;
// 表达有序业务数据或请求观测集合。
import java.util.List;
// 表达请求字段、响应证据或测试数据映射。
import java.util.Map;
// 引入 Set，为本场景提供所需的运行或测试能力。
import java.util.Set;
// 在独立线程提交撤权或并发请求，构造真实竞争时序。
import java.util.concurrent.CompletableFuture;
// 指定异步等待和缓存过期时间的单位。
import java.util.concurrent.TimeUnit;
// 控制故障只触发一次，避免恢复路径继续被探针干扰。
import java.util.concurrent.atomic.AtomicBoolean;
// 在每个测试后归档证据或恢复测试资源。
import org.junit.jupiter.api.AfterEach;
// 声明需要由 JUnit 执行的测试场景。
import org.junit.jupiter.api.Test;
// 引入 Timeout，为本场景提供所需的运行或测试能力。
import org.junit.jupiter.api.Timeout;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 获取测试应用随机分配的 HTTP 端口。
import org.springframework.boot.test.web.server.LocalServerPort;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 为合成用户生成与真实认证兼容的密码摘要。
import org.springframework.security.crypto.password.PasswordEncoder;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 把动态容器地址注册为 Spring 属性。
import org.springframework.test.context.DynamicPropertyRegistry;
// 标记动态属性注册入口。
import org.springframework.test.context.DynamicPropertySource;
// 保留真实 Bean 行为，并在目标方法边界加入可控探针。
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
// 引入 TransactionSynchronizationManager，为本场景提供所需的运行或测试能力。
import org.springframework.transaction.support.TransactionSynchronizationManager;
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 提供隔离的真实 MySQL 数据库。
import org.testcontainers.containers.MySQLContainer;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Prepared integration gate: execution requires separately approved isolated MySQL/Redis
 * startup, synthetic fixture writes and Testcontainers container cleanup. No image pulls.
 * The spy only observes/delegates real JDBC writes and coordinates a committed revocation;
 * it never supplies a business result or a replacement database response.
 */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "spring.datasource.hikari.maximum-pool-size=4", "spring.datasource.hikari.minimum-idle=2",
        "spring.datasource.hikari.connection-timeout=500",
        "smart-mall.search.product-cleanup.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false", "smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.infrastructure.minio.access-key=synthetic", "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=",
        "spring.elasticsearch.uris=http://127.0.0.1:1", "management.health.elasticsearch.enabled=false",
        "spring.data.redis.repositories.enabled=false", "spring.data.redis.ssl.enabled=false",
        "smart-mall.security.rbac.cache-ttl=10m",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 提供测试用 PII 加密或摘要材料。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk="
})
// 本集成测试验证已有 JWT 的库存读取、调整和幂等重放始终受当前数据库权限及仓库范围约束。
class InventoryFinalAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    private static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    private static final String PASSWORD = "SyntheticInventoryActorFence123!";
    // 定义管理员场景常量，为后续业务输入与断言提供稳定基准。
    private static final long ADMIN = 999901, OPERATOR = 999902, CUSTOMER = 999903;
    // 定义CUSTOM运营人员场景常量，为后续业务输入与断言提供稳定基准。
    private static final long CUSTOM_OPERATOR = 999904, CUSTOM_ROLE_ID = 999910;
    // 定义CUSTOM角色场景常量，为后续业务输入与断言提供稳定基准。
    private static final String CUSTOM_ROLE = "SYNTHETIC_INVENTORY_OPERATOR";
    // 定义分类场景常量，为后续业务输入与断言提供稳定基准。
    private static final long CATEGORY = 999911, PRODUCT = 999912, SKU = 999913;
    // 定义仓库ONE场景常量，为后续业务输入与断言提供稳定基准。
    private static final long WAREHOUSE_ONE = 999920, WAREHOUSE_TWO = 999921;
    // 定义库存ONE场景常量，为后续业务输入与断言提供稳定基准。
    private static final long INVENTORY_ONE = 999930, INVENTORY_TWO = 999931;
    // 定义ORIGINAL配置键场景常量，为后续业务输入与断言提供稳定基准。
    private static final String ORIGINAL_KEY = "999901-original-adjustment";
    // 定义MOVED配置键场景常量，为后续业务输入与断言提供稳定基准。
    private static final String MOVED_KEY = "999901-moved-adjustment";
    // 定义回滚配置键场景常量，为后续业务输入与断言提供稳定基准。
    private static final String ROLLBACK_KEY = "999901-revoked-after-ledger";
    // 定义REVOKED权限场景常量，为后续业务输入与断言提供稳定基准。
    private static final String REVOKED_PERMISSION = "synthetic:inventory:actor-fa-unused";

    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Container
    // 定义隔离的真实测试依赖容器，为持久化和故障场景提供运行环境。
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withDatabaseName("inventory_actor_final_authority_it")
            .withUsername("test").withPassword("synthetic-test");
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Container
    // 定义隔离的真实测试依赖容器，为持久化和故障场景提供运行环境。
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(name -> false).withExposedPorts(6379);

    // 声明动态属性入口，将容器映射端口和测试用配置注入 Spring。
    @DynamicPropertySource
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    static void properties(DynamicPropertyRegistry registry) {
        // 将数据源指向当前 MySQL 容器。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 绑定合成容器数据库账号。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 绑定合成容器数据库账号。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口。
        registry.add("spring.data.redis.host", REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口。
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 使用测试 Redis 的认证配置。
        registry.add("spring.data.redis.password", () -> "");
        // 使用合成 JWT 签名或验签密钥。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 使用合成 JWT 签名或验签密钥。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }

    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 encoder 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired PasswordEncoder encoder;
    // 注入 rbac 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired RbacCache rbac;
    // 注入 pool 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired HikariDataSource pool;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean JdbcInventoryAdjustmentRepository adjustments;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    private final List<Map<String, Object>> observations = Collections.synchronizedList(new ArrayList<>());
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    private final Map<String, Object> facts = Collections.synchronizedMap(new LinkedHashMap<>());
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    private boolean completed;

    // 声明需要执行的业务验证场景。
    @Test
    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Timeout(120)
    // 验证已有 JWT 的库存读取、调整和幂等重放始终受当前数据库权限及仓库范围约束。
    void currentDatabaseAuthorityAndWarehouseScopeGovernWarmJwtReadsWritesAndReplays() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin = login(ADMIN), operator = login(OPERATOR), customer = login(CUSTOMER);
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        get("anonymous-inventory", null, inventory(), 401);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        get("customer-inventory", customer, inventory(), 403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertInventoryIds(get("administrator-all-warehouses", admin, inventory(), 200),
                Set.of(INVENTORY_ONE, INVENTORY_TWO));
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertInventoryIds(get("operator-current-warehouse", operator, inventory(), 200), Set.of(INVENTORY_ONE));
        // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
        warm(OPERATOR, "FULFILLMENT_OPERATOR");
        // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
        warm(ADMIN, "PLATFORM_ADMIN");

        // 保存首次请求结果，供后续步骤读取、传递或核对本次业务结果。
        var first = adjust("first-adjustment", operator, INVENTORY_ONE, ORIGINAL_KEY, 1, 4, 200);
        // 核对 HTTP 响应头，验证会话绑定、幂等回放或内容类型等协议约定。
        assertThat(first.headers().firstValue("Idempotent-Replayed")).contains("false");
        // 核对 JSON 中的操作后的观测值上架现存，确认实际业务数据符合本场景的期望值。
        assertThat(data(first).path("afterOnHand").asInt()).isEqualTo(21);
        // 保存重放，供后续步骤读取、传递或核对本次业务结果。
        var replay = adjust("same-key-same-request-replay", operator, INVENTORY_ONE, ORIGINAL_KEY, 1, 4, 200);
        // 核对 HTTP 响应头，验证会话绑定、幂等回放或内容类型等协议约定。
        assertThat(replay.headers().firstValue("Idempotent-Replayed")).contains("true");
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertState(INVENTORY_ONE, 21, 5, 5);
        // 核对流水与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(logs(ORIGINAL_KEY)).isEqualTo(1);

        // 直接改变sys_user_warehouse的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_user_warehouse SET warehouse_id=? WHERE user_id=? AND warehouse_id=?",
                WAREHOUSE_TWO, OPERATOR, WAREHOUSE_ONE);
        // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
        warm(OPERATOR, "FULFILLMENT_OPERATOR");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertInventoryIds(get("same-jwt-after-current-warehouse-reassignment", operator, inventory(), 200),
                Set.of(INVENTORY_TWO));
        // 调用场景业务接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
        get("former-warehouse-ledger-not-readable", operator, ledger(INVENTORY_ONE), 404);
        // 提交带幂等键和期望版本的库存调整，检查仓库范围、当前权限与流水结果。
        adjust("former-warehouse-idempotent-replay-denied", operator, INVENTORY_ONE, ORIGINAL_KEY, 1, 4, 404);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertState(INVENTORY_ONE, 21, 5, 5);
        // 核对流水与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(logs(ORIGINAL_KEY)).isEqualTo(1);
        // 提交带幂等键和期望版本的库存调整，检查仓库范围、当前权限与流水结果。
        adjust("new-warehouse-adjustment", operator, INVENTORY_TWO, MOVED_KEY, 1, 2, 200);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertState(INVENTORY_TWO, 11, 2, 3);

        // 直接改变测试用户的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=?", OPERATOR);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            // 分别请求读取与写入接口，验证同一失效授权对两种操作都生效。
            rejectedReadAndWrite("disabled-current-user", operator);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 直接改变测试用户的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=?", OPERATOR);
        }
        // 直接改变测试用户的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_user SET deleted_at=CURRENT_TIMESTAMP(3) WHERE id=?", OPERATOR);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            // 分别请求读取与写入接口，验证同一失效授权对两种操作都生效。
            rejectedReadAndWrite("deleted-current-user", operator);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 直接改变测试用户的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE sys_user SET deleted_at=NULL WHERE id=?", OPERATOR);
        }

        // 直接改变角色定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='FULFILLMENT_OPERATOR'");
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            // 分别请求读取与写入接口，验证同一失效授权对两种操作都生效。
            rejectedReadAndWrite("disabled-current-role", operator);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 直接改变角色定义的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='FULFILLMENT_OPERATOR'");
        }
        // 替换用户的数据库角色，验证同一 JWT 在角色变化后使用当前范围。
        replaceRole(OPERATOR, "FULFILLMENT_OPERATOR", "CUSTOMER");
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            // 分别请求读取与写入接口，验证同一失效授权对两种操作都生效。
            rejectedReadAndWrite("removed-current-working-role", operator);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 替换用户的数据库角色，验证同一 JWT 在角色变化后使用当前范围。
            replaceRole(OPERATOR, "CUSTOMER", "FULFILLMENT_OPERATOR");
        }

        // 撤销库存权限定义或关联，验证库存读写及时拒绝旧身份。
        revokeInventoryPermission();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            // 分别请求读取与写入接口，验证同一失效授权对两种操作都生效。
            rejectedReadAndWrite("actor-role-revoked-current-inventory-permission", operator);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复库存权限，供恢复后的正常读写检查。
            restoreInventoryPermission();
        }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertInventoryIds(get("same-jwt-after-permission-restoration", operator, inventory(), 200),
                Set.of(INVENTORY_TWO));

        // 替换用户的数据库角色，验证同一 JWT 在角色变化后使用当前范围。
        replaceRole(ADMIN, "PLATFORM_ADMIN", "FULFILLMENT_OPERATOR");
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
            warm(ADMIN, "PLATFORM_ADMIN");
            // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            assertInventoryIds(get("cached-admin-current-db-downgraded-to-one-warehouse", admin, inventory(), 200),
                    Set.of(INVENTORY_ONE));
            // 调用场景业务接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
            get("cached-admin-cannot-read-other-warehouse-ledger", admin, ledger(INVENTORY_TWO), 404);
            // 提交带幂等键和期望版本的库存调整，检查仓库范围、当前权限与流水结果。
            adjust("cached-admin-cannot-adjust-other-warehouse", admin, INVENTORY_TWO,
                    "999901-downgraded-admin", 1, 3, 404);
            // 断言流水为零，确认失败或拒绝路径没有额外副作用。
            assertThat(logs("999901-downgraded-admin")).isZero();
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 替换用户的数据库角色，验证同一 JWT 在角色变化后使用当前范围。
            replaceRole(ADMIN, "FULFILLMENT_OPERATOR", "PLATFORM_ADMIN");
        }

        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        AtomicBoolean revokeOnce = new AtomicBoolean(true);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(invocation -> {
            // 保存调整，供后续步骤读取、传递或核对本次业务结果。
            InventoryAdjustment adjustment = invocation.getArgument(0);
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = invocation.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (ROLLBACK_KEY.equals(adjustment.idempotencyKey()) && revokeOnce.compareAndSet(true, false)) {
                // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                // 核对流水与预期一致，检查业务状态或持久化结果是否按约定变化。
                assertThat(logs(ROLLBACK_KEY)).isEqualTo(1);
                // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
                assertState(INVENTORY_TWO, 12, 2, 4);
                // 在独立线程执行授权变更，等待提交后让业务事务检查最新数据库权限。
                CompletableFuture.runAsync(this::revokePermissionOnIndependentConnection)
                        .get(5, TimeUnit.SECONDS);
            }
            // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
            return result;
        // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
        }).when(adjustments).insertAdjustment(any());
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
            warm(OPERATOR, "FULFILLMENT_OPERATOR");
            // 提交带幂等键和期望版本的库存调整，检查仓库范围、当前权限与流水结果。
            adjust("committed-revocation-after-real-inventory-and-ledger-write", operator,
                    INVENTORY_TWO, ROLLBACK_KEY, 1, 3, 403);
            // 核对revoke一次性开关的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(revokeOnce).isFalse();
            // 核对场景事实记录的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(facts).containsEntry("independentRevocationCommitted", true);
            // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
            assertState(INVENTORY_TWO, 11, 2, 3);
            // 断言流水为零，确认失败或拒绝路径没有额外副作用。
            assertThat(logs(ROLLBACK_KEY)).isZero();
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复库存权限，供恢复后的正常读写检查。
            restoreInventoryPermission();
            // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
            doCallRealMethod().when(adjustments).insertAdjustment(any());
        }
        // 提交带幂等键和期望版本的库存调整，检查仓库范围、当前权限与流水结果。
        adjust("same-failed-key-succeeds-after-permission-restoration", operator,
                INVENTORY_TWO, ROLLBACK_KEY, 1, 3, 200);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertState(INVENTORY_TWO, 12, 2, 4);
        // 核对流水与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(logs(ROLLBACK_KEY)).isEqualTo(1);
        // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
        warm(OPERATOR, "FULFILLMENT_OPERATOR");
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try (var heldOne = pool.getConnection(); var heldTwo = pool.getConnection(); var heldThree = pool.getConnection(); var heldFour = pool.getConnection()) {
            // 核对heldOne的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(heldOne.isClosed()).isFalse();
            // 核对heldTwo的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(heldTwo.isClosed()).isFalse();
            // 核对heldThree的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(heldThree.isClosed()).isFalse();
            // 核对heldFour的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(heldFour.isClosed()).isFalse();
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            get("warm-jwt-current-authorization-db-unavailable", operator, inventory(), 503);
        }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertInventoryIds(get("current-authorization-db-recovery", operator, inventory(), 200),
                Set.of(INVENTORY_TWO));
        // 断言数据库事实：统计库存流水的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE warehouse_id IN (?,?) AND sku_id=? AND biz_type='ADJUST'
                """, Integer.class, WAREHOUSE_ONE, WAREHOUSE_TWO, SKU)).isEqualTo(3);

        // The public contract permits any active role with an explicit inventory grant.
        // Add this independent actor only after the original three-ledger assertions.
        // 创建自定义角色、权限和仓库关联，验证权限范围独立于角色名称。
        customGrantFixtures();
        // 通过真实登录取得指定参与者身份，后续持续复用该令牌检验授权变化。
        String custom = login(CUSTOM_OPERATOR);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertInventoryIds(get("custom-granted-role-own-warehouse-inventory", custom, inventory(), 200),
                Set.of(INVENTORY_ONE));
        // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
        warm(CUSTOM_OPERATOR, CUSTOM_ROLE);
        // 核对当前权限读取器的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(rbac.find(CUSTOM_OPERATOR).orElseThrow().roles()).doesNotContain("PLATFORM_ADMIN");
        // 调用场景业务接口并保存结果供后续验证。
        var warehouses = data(get("custom-granted-role-own-warehouse-list", custom,
                "/api/v1/admin/warehouses", 200)).path("items");
        // 核对当前可访问仓库与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(warehouses.size()).isEqualTo(1);
        // 核对 JSON 中的业务标识，确认实际业务数据符合本场景的期望值。
        assertThat(warehouses.path(0).path("id").asText()).isEqualTo(Long.toString(WAREHOUSE_ONE));
        // 调用场景业务接口并保存结果供后续验证。
        var originalLedger = data(get("custom-granted-role-reads-existing-warehouse-ledger", custom,
                ledger(INVENTORY_ONE), 200));
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        assertThat(originalLedger.path("total").asInt()).isEqualTo(1);
        // 核对 JSON 中的业务明细 / 业务标识 / 流水标识，确认实际业务数据符合本场景的期望值。
        assertThat(originalLedger.path("items").path(0).path("id").asText())
                .isEqualTo(data(first).path("ledgerId").asText());
        // 核对 JSON 中的业务明细 / actor用户标识，确认实际业务数据符合本场景的期望值。
        assertThat(originalLedger.path("items").path(0).path("actorUserId").asText())
                .isEqualTo(Long.toString(OPERATOR));
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 404（资源不存在或不可见）。
        get("custom-granted-role-other-warehouse-ledger-denied", custom, ledger(INVENTORY_TWO), 404);
        // 提交带幂等键和期望版本的库存调整，检查仓库范围、当前权限与流水结果。
        adjust("custom-granted-role-other-warehouse-adjustment-denied", custom, INVENTORY_TWO,
                "999901-custom-cross-warehouse", 1, 4, 404);
        // 断言流水为零，确认失败或拒绝路径没有额外副作用。
        assertThat(logs("999901-custom-cross-warehouse")).isZero();
        // 保存自定义角色身份调整，供后续步骤读取、传递或核对本次业务结果。
        var customAdjustment = adjust("custom-granted-role-own-warehouse-adjustment", custom, INVENTORY_ONE,
                "999901-custom-own-warehouse", 1, 5, 200);
        // 核对 JSON 中的actor用户标识，确认实际业务数据符合本场景的期望值。
        assertThat(data(customAdjustment).path("actorUserId").asText()).isEqualTo(Long.toString(CUSTOM_OPERATOR));
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertState(INVENTORY_ONE, 22, 5, 6);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertState(INVENTORY_TWO, 12, 2, 4);
        // 核对流水与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(logs("999901-custom-own-warehouse")).isEqualTo(1);
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        assertThat(data(get("custom-granted-role-sees-new-own-ledger", custom, ledger(INVENTORY_ONE), 200))
                .path("total").asInt()).isEqualTo(2);
        // 断言数据库事实：统计库存流水的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE warehouse_id IN (?,?) AND sku_id=? AND biz_type='ADJUST'
                """, Integer.class, WAREHOUSE_ONE, WAREHOUSE_TWO, SKU)).isEqualTo(4);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for (String table : List.of("ai_chat_message", "ai_trace", "ops_index_job", "ops_outbox_event")) {
            // 断言数据库事实：统计场景数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class)).as(table).isZero();
        }
        // 把originalScenario调整Ledgers写入校验报告，供统一验收核对。
        facts.put("originalScenarioAdjustmentLedgers", 3);
        // 把最终调整Ledgers写入校验报告，供统一验收核对。
        facts.put("finalAdjustmentLedgers", 4);
        // 把explicitCustom角色Grant、用户主键、数据库角色标识写入校验报告，供统一验收核对。
        facts.put("explicitCustomRoleGrant", Map.of("userId", CUSTOM_OPERATOR, "roleId", CUSTOM_ROLE_ID,
                "roleCode", CUSTOM_ROLE, "warehouseId", WAREHOUSE_ONE));
        // 把applicationHTTP请求记录IncludingLogins写入校验报告，供统一验收核对。
        facts.put("applicationHttpRequestsIncludingLogins", observations.size());
        // 把模型请求记录写入校验报告，供统一验收核对。
        facts.put("modelRequests", 0);
        // 把会话及状态夹具Ids写入校验报告，供统一验收核对。
        facts.put("fixtureIds", List.of(ADMIN, OPERATOR, CUSTOMER, CUSTOM_OPERATOR, CUSTOM_ROLE_ID, CATEGORY, PRODUCT, SKU,
                WAREHOUSE_ONE, WAREHOUSE_TWO, INVENTORY_ONE, INVENTORY_TWO));
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        completed = true;
    }

    // 分别请求读取与写入接口，验证同一失效授权对两种操作都生效。
    private void rejectedReadAndWrite(String name, String token) throws Exception {
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        get(name + "-read", token, inventory(), 403);
        // 保存幂等或缓存键，供后续步骤读取、传递或核对本次业务结果。
        String key = "999901-" + name;
        // 提交带幂等键和期望版本的库存调整，检查仓库范围、当前权限与流水结果。
        adjust(name + "-write", token, INVENTORY_TWO, key, 1, 3, 403);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertState(INVENTORY_TWO, 11, 2, 3);
        // 断言流水为零，确认失败或拒绝路径没有额外副作用。
        assertThat(logs(key)).isZero();
    }

    // 预热指定用户的授权缓存，随后通过撤权场景确认缓存不会扩大权限。
    private void warm(long userId, String role) {
        // 保存缓存中的授权快照，供后续步骤读取、传递或核对本次业务结果。
        var cached = rbac.find(userId).orElseThrow();
        // 核对缓存中的授权快照的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(cached.roles()).contains(role);
        // 核对缓存中的授权快照的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(cached.permissions()).contains("inventory:manage");
    }

    // 替换用户的数据库角色，验证同一 JWT 在角色变化后使用当前范围。
    private void replaceRole(long userId, String before, String after) {
        // 修改数据库中的当前授权，验证已签发 JWT 或缓存不能绕过权限变化。
        int changed = jdbc.update("""
                UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code=?)
                WHERE user_id=? AND role_id=(SELECT id FROM sys_role WHERE role_code=?)
                """, after, userId, before);
        // 核对changed与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(changed).isEqualTo(1);
    }

    // 撤销库存权限定义或关联，验证库存读写及时拒绝旧身份。
    private void revokeInventoryPermission() {
        // 断言数据库事实：撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", OPERATOR)).isEqualTo(1);
    }

    // 恢复库存权限，供恢复后的正常读写检查。
    private void restoreInventoryPermission() {
        // 断言数据库事实：为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        assertThat(jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR'", OPERATOR)).isEqualTo(1);
    }

    // 用独立且自动提交的数据库连接撤权，避免随被测业务事务一起回滚。
    private void revokePermissionOnIndependentConnection() {
        // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try (var connection = pool.getConnection();
             // 撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
             var statement = connection.prepareStatement(
                     "DELETE FROM sys_user_role WHERE user_id=?")) {
            // 确认独立连接自动提交，使权限撤销不会随业务事务一起回滚。
            assertThat(connection.getAutoCommit()).isTrue();
            // 为独立撤权 SQL 绑定用户或权限参数，使授权变化仅影响当前测试对象。
            statement.setLong(1, OPERATOR);
            // 核对statement与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(statement.executeUpdate()).isEqualTo(1);
            // 把independentRevocationCommitted写入校验报告，供统一验收核对。
            facts.put("independentRevocationCommitted", true);
        // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
        } catch (java.sql.SQLException exception) {
            // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
            throw new IllegalStateException("Synthetic inventory actor role revocation failed.", exception);
        }
    }

    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    private void fixtures() {
        // 逐个准备参与者或角色关联，覆盖不同授权范围。
        for (long userId : List.of(ADMIN, OPERATOR, CUSTOMER)) {
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("""
                    INSERT INTO sys_user(id,username,password_hash,nickname,status)
                    VALUES (?,?,?,'Synthetic inventory authority','ACTIVE')
                    """, userId, "inventory_authority_" + userId, encoder.encode(PASSWORD));
            // 保存数据库角色，供后续步骤读取、传递或核对本次业务结果。
            String role = userId == ADMIN ? "PLATFORM_ADMIN" : userId == OPERATOR ? "FULFILLMENT_OPERATOR" : "CUSTOMER";
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",
                    userId, role);
        }
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO mall_category(id,parent_id,category_code,name,level,path,status)
                VALUES (?,NULL,'SYNTHETIC-INVENTORY-999901','Synthetic inventory root',1,'/','ENABLED')
                """, CATEGORY);
        // 插入商品夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO mall_product(id,product_no,category_id,title,status,created_by,updated_by)
                VALUES (?,'SYNTHETIC-INVENTORY-999901',?,'Synthetic inventory product','ON_SALE',?,?)
                """, PRODUCT, CATEGORY, ADMIN, ADMIN);
        // 插入SKU夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status)
                VALUES (?,?,'SYNTHETIC-INVENTORY-999901',JSON_OBJECT(),
                        UNHEX(SHA2('synthetic-inventory-999901',256)),99.00,'ENABLED')
                """, SKU, PRODUCT);
        // 插入仓库夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES
                (?,'SYNTHETIC-INV-999901-A','Synthetic inventory warehouse A','ENABLED'),
                (?,'SYNTHETIC-INV-999901-B','Synthetic inventory warehouse B','ENABLED')
                """, WAREHOUSE_ONE, WAREHOUSE_TWO);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("""
                INSERT INTO sys_user_warehouse(user_id,warehouse_id,assigned_by) VALUES (?,?,?),(?,?,?)
                """, OPERATOR, WAREHOUSE_ONE, ADMIN, ADMIN, WAREHOUSE_ONE, ADMIN);
        // 插入仓库库存夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO mall_inventory(id,warehouse_id,sku_id,on_hand_qty,reserved_qty,version)
                VALUES (?,?,?,20,5,4),(?,?,?,10,2,2)
                """, INVENTORY_ONE, WAREHOUSE_ONE, SKU, INVENTORY_TWO, WAREHOUSE_TWO, SKU);
    }

    // 创建自定义角色、权限和仓库关联，验证权限范围独立于角色名称。
    private void customGrantFixtures() {
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("""
                INSERT INTO sys_user(id,username,password_hash,nickname,status)
                VALUES (?,?,?,'Synthetic explicit inventory grant','ACTIVE')
                """, CUSTOM_OPERATOR, "inventory_authority_" + CUSTOM_OPERATOR, encoder.encode(PASSWORD));
        // 插入角色定义夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO sys_role(id,role_code,role_name,built_in,status)
                VALUES (?,?,'Synthetic explicit inventory operator',0,'ACTIVE')
                """, CUSTOM_ROLE_ID, CUSTOM_ROLE);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (?,?)", CUSTOM_OPERATOR, CUSTOM_ROLE_ID);
        // 断言数据库事实：写入角色与权限关联，恢复或准备场景需要的数据库授权。
        assertThat(jdbc.update("""
                INSERT INTO sys_role_permission(role_id,permission_id)
                SELECT ?,id FROM sys_permission WHERE permission_code='inventory:manage'
                """, CUSTOM_ROLE_ID)).isEqualTo(1);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id,assigned_by) VALUES (?,?,?)",
                CUSTOM_OPERATOR, WAREHOUSE_ONE, ADMIN);
    }

    // 核对库存列表仅包含当前仓库范围允许的记录，防止越权读取。
    private void assertInventoryIds(HttpResponse<String> response, Set<Long> expected) throws Exception {
        // 保存分页结果，供后续步骤读取、传递或核对本次业务结果。
        JsonNode page = data(response);
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        Set<Long> ids = new HashSet<>();
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for (JsonNode row : page.path("items")) {
            // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
            ids.add(Long.parseLong(row.path("id").asText()));
        }
        // 核对业务标识集合与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(ids).isEqualTo(expected);
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        assertThat(page.path("total").asInt()).isEqualTo(expected.size());
    }

    // 核对数据库中的业务状态与版本，验证成功写入及失败回滚。
    private void assertState(long inventoryId, int onHand, int reserved, int version) {
        // 查询仓库库存的实际数据，供接口结果或业务状态断言使用。
        var state = jdbc.queryForMap("SELECT on_hand_qty,reserved_qty,version FROM mall_inventory WHERE id=?", inventoryId);
        // 核对本次业务结果与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(((Number) state.get("on_hand_qty")).intValue()).isEqualTo(onHand);
        // 核对本次业务结果与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(((Number) state.get("reserved_qty")).intValue()).isEqualTo(reserved);
        // 核对本次业务结果与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(((Number) state.get("version")).intValue()).isEqualTo(version);
    }

    // 统计指定幂等键的库存流水，确认重放与回滚不会重复记账。
    private int logs(String key) {
        // 统计库存流水的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        return jdbc.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE idempotency_key=? AND biz_type='ADJUST'",
                Integer.class, key);
    }

    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    private String login(long userId) throws Exception {
        // 调用/api/v1/auth/login 接口并保存结果供后续验证。
        var response = request("login-" + userId, null, "POST", "/api/v1/auth/login",
                JSON.writeValueAsString(Map.of("account", "inventory_authority_" + userId, "password", PASSWORD)),
                null, 200);
        // 保存访问令牌，供后续步骤读取、传递或核对本次业务结果。
        String token = data(response).path("accessToken").asText();
        // 核对访问令牌的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(token).isNotBlank();
        // 返回访问令牌，供调用方继续业务验证。
        return token;
    }

    // 发送带可选身份的 GET 请求，并核对本场景期望的状态码。 参数依次提供场景名称、访问令牌、业务接口路径、状态。
    private HttpResponse<String> get(String name, String token, String path, int status) throws Exception {
        // 复用统一请求入口返回本次业务结果，使身份、请求体和预期状态保持一致。
        return request(name, token, "GET", path, null, null, status);
    }

    // 提交带幂等键和期望版本的库存调整，检查仓库范围、当前权限与流水结果。
    private HttpResponse<String> adjust(String name, String token, long inventoryId, String key,
            int delta, int version, int status) throws Exception {
        // 复用统一请求入口返回本次业务结果，使身份、请求体和预期状态保持一致。
        return request(name, token, "POST", inventory() + "/" + inventoryId + "/adjustments",
                JSON.writeValueAsString(Map.of("deltaOnHand", delta, "version", version, "reason", "Synthetic count")),
                key, status);
    }

    // 调用场景业务接口并保存结果供后续验证。
    private HttpResponse<String> request(String name, String token, String method, String path,
            String body, String key, int status) throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(10));
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 携带幂等键，绑定重复提交。
        if (key != null) builder.header("Idempotency-Key", key);
        // 声明 JSON 请求体格式。
        if (body != null) builder.header("Content-Type", "application/json");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response = http.send(builder.method(method, body == null
                ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case", name, "status", response.statusCode(),
                "traceId", response.headers().firstValue("X-Trace-Id").orElse("")));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(response.statusCode()).as(name + " " + response.body()).isEqualTo(status);
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain("SQLSTATE", "INSERT INTO", "UPDATE sys_", "jdbc:", "password_hash");
        // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
        if (status >= 400) {
            // 核对 JSON 中的编码，确认实际业务数据符合本场景的期望值。
            assertThat(JSON.readTree(response.body()).path("code").asText()).startsWith("ERR-");
        }
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return response;
    }

    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    private JsonNode data(HttpResponse<String> response) throws Exception {
        // 解析并返回业务 data 节点，供后续字段读取和断言。
        return JSON.readTree(response.body()).path("data");
    }

    // 构造库存读取仓储，让本场景请求或 Redis 检查绑定到指定业务对象。
    private String inventory() { return "/api/v1/admin/inventory"; }
    // 构造流水，让本场景请求或 Redis 检查绑定到指定业务对象。
    private String ledger(long id) { return inventory() + "/" + id + "/logs"; }

    // 每个测试结束后执行恢复、归档或资源释放。
    @AfterEach
    // 归档本场景的 HTTP 观测结果和事实，保留自动检查的证据。
    void archive() throws Exception {
        // 确定本场景的报告或夹具路径，将测试证据保存到指定位置。
        Path output = Path.of(System.getProperty("smartmall.gate.inventory-actor-final-authority-output",
                "target/gates/inventory-actor-final-authority-http.json"));
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        String result = JSON.writerWithDefaultPrettyPrinter().writeValueAsString(Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed,
                "applicationHttpRequestsIncludingLogins", observations.size(), "requests", observations, "facts", facts,
                "scope", "Synthetic isolated MySQL/Redis, real HTTP login and warm JWT/cache, current inventory authority, live warehouse reassignment, actual JDBC write then independent committed revocation",
                "limitations", "Single application and synthetic fixtures; no formal provider, frontend, multi-instance, process death, or system acceptance"));
        // 把本测试使用的夹具或观测数据写入任务指定文件。
        Files.writeString(output, result, StandardOpenOption.CREATE_NEW);
    }
}
