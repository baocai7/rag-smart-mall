// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Spring 认证与权限支持。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入订单、支付及库存生命周期相关类型，供当前集成场景装配与验证。
import com.example.smartmall.trade.application.OrderLifecycleService;
// 引入订单、支付及库存生命周期相关类型，供当前集成场景装配与验证。
import com.example.smartmall.trade.application.OrderTimeoutJob;
// 引入 Java 测试字节流与本地响应处理工具。
import java.nio.charset.StandardCharsets;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Instant;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.ArrayList;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.Base64;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.List;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.CountDownLatch;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.ExecutorService;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.Executors;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.TimeUnit;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.BeforeEach;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.Test;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 模拟 Servlet 请求验证支持。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.http.MediaType;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 认证与权限支持。
import org.springframework.security.core.GrantedAuthority;
// 引入 Spring 认证与权限支持。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 引入 Spring 测试上下文生命周期隔离支持。
import org.springframework.test.annotation.DirtiesContext;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入 Spring 模拟 Servlet 请求验证支持。
import org.springframework.test.web.servlet.MockMvc;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.utility.DockerImageName;

// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(properties = {"smart-mall.rag.recovery.enabled=false",
        // 关闭知识索引工作线程；关闭商品增量工作线程。
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        // 使用 Redis 容器实际宿主地址；使用 Redis 映射到宿主机的端口。
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=1"})
// 启用 MockMvc，通过 Spring Servlet 过滤器与控制器链验证接口。
@AutoConfigureMockMvc
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 验证订单取消、收货和超时关闭的集成行为。
class OrderLifecycleIT {

    // 保存 OWNER_ID 业务标识，供本类场景共享。
    private static final long OWNER_ID = 9_821_000_000_000_001L;
    // 保存 OTHER_OWNER_ID 业务标识，供本类场景共享。
    private static final long OTHER_OWNER_ID = 9_821_000_000_000_002L;
    // 保存 CATEGORY_ID 业务标识，供本类场景共享。
    private static final long CATEGORY_ID = 9_821_000_000_000_101L;
    // 保存 PRODUCT_ID 业务标识，供本类场景共享。
    private static final long PRODUCT_ID = 9_821_000_000_000_102L;
    // 保存 SKU_ID 业务标识，供本类场景共享。
    private static final long SKU_ID = 9_821_000_000_000_103L;
    // 保存 WAREHOUSE_ONE_ID 业务标识，供本类场景共享。
    private static final long WAREHOUSE_ONE_ID = 9_821_000_000_000_104L;
    // 保存 WAREHOUSE_TWO_ID 业务标识，供本类场景共享。
    private static final long WAREHOUSE_TWO_ID = 9_821_000_000_000_105L;
    // 保存 INVENTORY_ONE_ID 业务标识，供本类场景共享。
    private static final long INVENTORY_ONE_ID = 9_821_000_000_000_106L;
    // 保存 INVENTORY_TWO_ID 业务标识，供本类场景共享。
    private static final long INVENTORY_TWO_ID = 9_821_000_000_000_107L;
    // 保存 ORDER_CANCEL_ID 业务标识，供本类场景共享。
    private static final long ORDER_CANCEL_ID = 9_821_000_000_000_201L;
    // 保存 ORDER_CONFIRM_ID 业务标识，供本类场景共享。
    private static final long ORDER_CONFIRM_ID = 9_821_000_000_000_202L;
    // 保存 ORDER_ILLEGAL_ID 业务标识，供本类场景共享。
    private static final long ORDER_ILLEGAL_ID = 9_821_000_000_000_203L;
    // 保存 ORDER_CANCEL_WINS_ID 业务标识，供本类场景共享。
    private static final long ORDER_CANCEL_WINS_ID = 9_821_000_000_000_204L;
    // 保存 ORDER_PAYMENT_WINS_ID 业务标识，供本类场景共享。
    private static final long ORDER_PAYMENT_WINS_ID = 9_821_000_000_000_205L;
    // 保存 ORDER_TIMEOUT_ID 业务标识，供本类场景共享。
    private static final long ORDER_TIMEOUT_ID = 9_821_000_000_000_206L;
    // 保存 ORDER_RACE_ID 业务标识，供本类场景共享。
    private static final long ORDER_RACE_ID = 9_821_000_000_000_207L;
    // 保存 TRACE_ID 业务标识，供本类场景共享。
    private static final String TRACE_ID = "01J00000000000000000000000";
    // 将合成测试值编码为 Base64 安全配置字符串。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 将合成测试值编码为 Base64 安全配置字符串。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 固定 MySQL 测试镜像版本，保持数据库约束行为可重复。
            DockerImageName.parse("mysql:8.0.36"))
            // 隔离测试数据库名称。
            .withDatabaseName("smart_mall_order_lifecycle_it")
            // 设置合成数据库用户名。
            .withUsername("smart_mall_test")
            // 设置合成测试口令。
            .withPassword("smart_mall_test_password");

    // 将下面的方法作为容器连接参数的动态配置来源。
    @DynamicPropertySource
    // 将容器连接参数与测试配置传入应用上下文。
    // 参数 registry：动态配置注册器。
    static void registerProperties(DynamicPropertyRegistry registry) {
        // 使用测试 MySQL 容器的 JDBC 地址。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 使用测试数据库用户名。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 使用容器合成数据库口令。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 配置合成的个人信息加密密钥。
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 配置合成的个人信息摘要密钥。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 使用测试专用 JWT 私钥进行签名。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 使用测试专用 JWT 公钥验证令牌。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 限定测试浏览器来源以验证 CORS。
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        // 按夹具设置ES 健康检查。
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        // 按夹具设置Redis 仓储扫描。
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        // 按夹具设置springdoc.api-docs.enabled。
        registry.add("springdoc.api-docs.enabled", () -> "false");
        // 按夹具设置订单超时任务。
        registry.add("smart-mall.trade.order-timeout.enabled", () -> "true");
        // 延后自动轮询，避免与手动故障交错争抢任务。
        registry.add("smart-mall.trade.order-timeout.initial-delay-ms", () -> "3600000");
    }

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 经过 Spring Servlet 链的测试客户端，供后续测试步骤使用。
    private MockMvc mockMvc;

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 jdbcTemplate，供后续测试步骤使用。
    private JdbcTemplate jdbcTemplate;

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 lifecycleService，供后续测试步骤使用。
    private OrderLifecycleService lifecycleService;

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 orderTimeoutJob，供后续测试步骤使用。
    private OrderTimeoutJob orderTimeoutJob;

    // 在每个用例前准备隔离状态。
    @BeforeEach
    // 将测试用户、订单等状态恢复到本用例的已知起点。
    void resetState() {
        // 移除订单状态流水中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_order_status_log WHERE order_id BETWEEN ? AND ?",
                // 绑定本次调用的参数：ORDER_CANCEL_ID, ORDER_RACE_ID；所属方、记录范围和预期值由当前场景明确给定。
                ORDER_CANCEL_ID, ORDER_RACE_ID);
        // 移除支付记录中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_payment WHERE order_id BETWEEN ? AND ?",
                // 绑定本次调用的参数：ORDER_CANCEL_ID, ORDER_RACE_ID；所属方、记录范围和预期值由当前场景明确给定。
                ORDER_CANCEL_ID, ORDER_RACE_ID);
        // 移除库存流水中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_inventory_log WHERE order_id BETWEEN ? AND ?",
                // 绑定本次调用的参数：ORDER_CANCEL_ID, ORDER_RACE_ID；所属方、记录范围和预期值由当前场景明确给定。
                ORDER_CANCEL_ID, ORDER_RACE_ID);
        // 移除订单中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_order WHERE id BETWEEN ? AND ?",
                // 绑定本次调用的参数：ORDER_CANCEL_ID, ORDER_RACE_ID；所属方、记录范围和预期值由当前场景明确给定。
                ORDER_CANCEL_ID, ORDER_RACE_ID);
        // 移除库存中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id IN (?, ?)",
                // 绑定本次调用的参数：INVENTORY_ONE_ID, INVENTORY_TWO_ID；所属方、记录范围和预期值由当前场景明确给定。
                INVENTORY_ONE_ID, INVENTORY_TWO_ID);
        // 移除仓库中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id IN (?, ?)",
                // 绑定本次调用的参数：WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID；所属方、记录范围和预期值由当前场景明确给定。
                WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        // 移除SKU中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id = ?", SKU_ID);
        // 移除商品中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        // 移除商品分类中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        // 删除用户当前角色关联，模拟已签发 JWT 仍有效时的数据库撤权。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)",
                // 绑定本次调用的参数：OWNER_ID, OTHER_OWNER_ID；所属方、记录范围和预期值由当前场景明确给定。
                OWNER_ID, OTHER_OWNER_ID);
        // 移除用户账户中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?)", OWNER_ID, OTHER_OWNER_ID);

        // 插入合成用户，作为订单或支付记录的所属方。
        createUser(OWNER_ID, "lifecycle-owner");
        // 插入合成用户，作为订单或支付记录的所属方。
        createUser(OTHER_OWNER_ID, "lifecycle-other");
        // 插入商品目录和库存夹具，为预留及释放断言提供基数。
        insertCatalogAndInventory();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证未登录与缺少对应操作权限的请求被拒绝。
    void requiresAuthenticationAndActionPermissions() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_CANCEL_ID, OWNER_ID, "PENDING_PAYMENT", 0);

        // 场景 /api/v1/orders/{orderId}/cancel：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_ID)
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content("{}"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isUnauthorized())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-004"。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 场景 /api/v1/orders/{orderId}/cancel：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_ID)
                        .with(customer(OWNER_ID, "order:read-own"))
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content("{}"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isForbidden())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_CONFIRM_ID, OWNER_ID, "SHIPPED", 0);
        // 场景 /api/v1/orders/{orderId}/confirm：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_CONFIRM_ID)
                        .with(customer(OWNER_ID, "order:cancel-own")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isForbidden())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证取消待支付订单会释放各条库存预留，重复取消不会重复释放。
    void cancelsPendingOrderAndReleasesEachReservationExactlyOnce() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_CANCEL_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        // 插入订单库存预留，供释放幂等性验证。
        insertReservation(ORDER_CANCEL_ID, WAREHOUSE_ONE_ID, INVENTORY_ONE_ID, 2, 3, 301);
        // 插入订单库存预留，供释放幂等性验证。
        insertReservation(ORDER_CANCEL_ID, WAREHOUSE_TWO_ID, INVENTORY_TWO_ID, 1, 1, 302);

        // 场景 /api/v1/orders/{orderId}/cancel：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content("{\"reason\":\"Changed my mind\"}"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(header().string("Idempotent-Replayed", "false"))
                // 核对响应 JSON 字段 $.data.status 的值为 "CANCELLED"。
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                // 核对响应 JSON 字段 $.data.version 的值为 1。
                .andExpect(jsonPath("$.data.version").value(1))
                // 核对响应 JSON 字段 $.data.cancelReason 的值为 "Changed my mind"。
                .andExpect(jsonPath("$.data.cancelReason").value("Changed my mind"));

        // 断言 orderStatus(ORDER_CANCEL_ID)等于 "CANCELLED"。
        assertThat(orderStatus(ORDER_CANCEL_ID)).isEqualTo("CANCELLED");
        // 断言 inventoryReserved(INVENTORY_ONE_ID)等于 1。
        assertThat(inventoryReserved(INVENTORY_ONE_ID)).isEqualTo(1);
        // 断言 inventoryReserved(INVENTORY_TWO_ID)为零。
        assertThat(inventoryReserved(INVENTORY_TWO_ID)).isZero();
        // 断言 countReleaseLogs(ORDER_CANCEL_ID)等于 2。
        assertThat(countReleaseLogs(ORDER_CANCEL_ID)).isEqualTo(2);
        // 断言 countStatusLogs(ORDER_CANCEL_ID, "CANCELLED")等于 1。
        assertThat(countStatusLogs(ORDER_CANCEL_ID, "CANCELLED")).isEqualTo(1);

        // 场景 /api/v1/orders/{orderId}/cancel：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content("{\"reason\":\"Retry must not release again\"}"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(header().string("Idempotent-Replayed", "true"))
                // 核对响应 JSON 字段 $.data.cancelReason 的值为 "Changed my mind"。
                .andExpect(jsonPath("$.data.cancelReason").value("Changed my mind"));

        // 断言 inventoryReserved(INVENTORY_ONE_ID)等于 1。
        assertThat(inventoryReserved(INVENTORY_ONE_ID)).isEqualTo(1);
        // 断言 countReleaseLogs(ORDER_CANCEL_ID)等于 2。
        assertThat(countReleaseLogs(ORDER_CANCEL_ID)).isEqualTo(2);
        // 断言 countStatusLogs(ORDER_CANCEL_ID, "CANCELLED")等于 1。
        assertThat(countStatusLogs(ORDER_CANCEL_ID, "CANCELLED")).isEqualTo(1);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证已发货订单只能完成一次确认收货及状态流水。
    void confirmsShippedOrderExactlyOnce() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_CONFIRM_ID, OWNER_ID, "SHIPPED", 4);

        // 场景 /api/v1/orders/{orderId}/confirm：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_CONFIRM_ID)
                        .with(customer(OWNER_ID, "order:confirm-own")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(header().string("Idempotent-Replayed", "false"))
                // 核对响应 JSON 字段 $.data.status 的值为 "COMPLETED"。
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                // 核对响应 JSON 字段 $.data.version 的值为 5。
                .andExpect(jsonPath("$.data.version").value(5))
                // 要求响应 $.data.completedAt 字段包含实际值。
                .andExpect(jsonPath("$.data.completedAt").isNotEmpty());

        // 断言 orderStatus(ORDER_CONFIRM_ID)等于 "COMPLETED"。
        assertThat(orderStatus(ORDER_CONFIRM_ID)).isEqualTo("COMPLETED");
        // 断言 jdbcTemplate.queryForObject(等于 1。
        assertThat(jdbcTemplate.queryForObject(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT completed_at IS NOT NULL FROM mall_order WHERE id = ?",
                // 断言 上一行选定的业务结果为真。
                Boolean.class, ORDER_CONFIRM_ID)).isTrue();
        // 断言 countStatusLogs(ORDER_CONFIRM_ID, "COMPLETED")等于 1。
        assertThat(countStatusLogs(ORDER_CONFIRM_ID, "COMPLETED")).isEqualTo(1);

        // 场景 /api/v1/orders/{orderId}/confirm：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_CONFIRM_ID)
                        .with(customer(OWNER_ID, "order:confirm-own")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(header().string("Idempotent-Replayed", "true"))
                // 核对响应 JSON 字段 $.data.version 的值为 5。
                .andExpect(jsonPath("$.data.version").value(5));

        // 断言 countStatusLogs(ORDER_CONFIRM_ID, "COMPLETED")等于 1。
        assertThat(countStatusLogs(ORDER_CONFIRM_ID, "COMPLETED")).isEqualTo(1);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证其他用户的订单不可见，并拒绝不合法的状态和取消原因。
    void hidesForeignOrdersAndRejectsIllegalStatesAndReasons() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_ILLEGAL_ID, OWNER_ID, "PAID", 1);

        // 场景 /api/v1/orders/{orderId}/cancel：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_ILLEGAL_ID)
                        .with(customer(OTHER_OWNER_ID, "order:cancel-own"))
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content("{}"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isNotFound())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 场景 /api/v1/orders/{orderId}/cancel：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_ILLEGAL_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content("{}"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isConflict())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 场景 /api/v1/orders/{orderId}/confirm：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_ILLEGAL_ID)
                        .with(customer(OWNER_ID, "order:confirm-own")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isConflict())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_CANCEL_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        // 场景 /api/v1/orders/{orderId}/cancel：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content("{\"reason\":\"" + "x".repeat(256) + "\"}"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isBadRequest())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 交错支付与取消操作，验证首个提交者获胜且库存预留不被重复处理。
    void firstCommittedPaymentOrCancellationWinsWithoutInventoryCorruption() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_CANCEL_WINS_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        // 插入订单库存预留，供释放幂等性验证。
        insertReservation(ORDER_CANCEL_WINS_ID, WAREHOUSE_ONE_ID, INVENTORY_ONE_ID, 2, 2, 401);

        // 场景 /api/v1/orders/{orderId}/cancel：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_CANCEL_WINS_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content("{}"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk());
        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "lifecycle-cancel-wins")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_CANCEL_WINS_ID)))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isConflict())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));
        // 断言 orderStatus(ORDER_CANCEL_WINS_ID)等于 "CANCELLED"。
        assertThat(orderStatus(ORDER_CANCEL_WINS_ID)).isEqualTo("CANCELLED");
        // 断言 countSuccessfulPayments(ORDER_CANCEL_WINS_ID)为零。
        assertThat(countSuccessfulPayments(ORDER_CANCEL_WINS_ID)).isZero();
        // 断言 inventoryReserved(INVENTORY_ONE_ID)为零。
        assertThat(inventoryReserved(INVENTORY_ONE_ID)).isZero();

        // 更新库存的 reserved_qty = 2，构造当前测试需要的状态或故障条件。
        jdbcTemplate.update("UPDATE mall_inventory SET reserved_qty = 2 WHERE id = ?",
                // 绑定本次调用的参数：INVENTORY_ONE_ID；所属方、记录范围和预期值由当前场景明确给定。
                INVENTORY_ONE_ID);
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_PAYMENT_WINS_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        // 插入订单库存预留，供释放幂等性验证。
        insertReservation(ORDER_PAYMENT_WINS_ID, WAREHOUSE_ONE_ID, INVENTORY_ONE_ID, 2, 2, 402);

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "lifecycle-payment-wins")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_PAYMENT_WINS_ID)))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isCreated());
        // 场景 /api/v1/orders/{orderId}/cancel：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/orders/{orderId}/cancel", ORDER_PAYMENT_WINS_ID)
                        .with(customer(OWNER_ID, "order:cancel-own"))
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content("{}"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isConflict())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));
        // 断言 orderStatus(ORDER_PAYMENT_WINS_ID)等于 "PAID"。
        assertThat(orderStatus(ORDER_PAYMENT_WINS_ID)).isEqualTo("PAID");
        // 断言 countSuccessfulPayments(ORDER_PAYMENT_WINS_ID)等于 1。
        assertThat(countSuccessfulPayments(ORDER_PAYMENT_WINS_ID)).isEqualTo(1);
        // 断言 inventoryReserved(INVENTORY_ONE_ID)等于 2。
        assertThat(inventoryReserved(INVENTORY_ONE_ID)).isEqualTo(2);
        // 断言 countReleaseLogs(ORDER_PAYMENT_WINS_ID)为零。
        assertThat(countReleaseLogs(ORDER_PAYMENT_WINS_ID)).isZero();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证超时任务以系统身份关闭过期待支付订单并释放库存。
    void cancelsExpiredPendingOrderAsSystemActor() {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_TIMEOUT_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        // 插入订单库存预留，供释放幂等性验证。
        insertReservation(ORDER_TIMEOUT_ID, WAREHOUSE_ONE_ID, INVENTORY_ONE_ID, 2, 2, 403);
        // 更新订单的 指定状态字段，构造当前测试需要的状态或故障条件。
        jdbcTemplate.update("""
                UPDATE mall_order
                SET created_at = DATE_SUB(CURRENT_TIMESTAMP(3), INTERVAL 31 MINUTE)
                WHERE id = ?
                """, ORDER_TIMEOUT_ID);

        // 直接调用实际超时扫描任务，验证系统关闭订单与库存释放。
        orderTimeoutJob.cancelExpiredOrders();

        // 断言 orderStatus(ORDER_TIMEOUT_ID)等于 "CANCELLED"。
        assertThat(orderStatus(ORDER_TIMEOUT_ID)).isEqualTo("CANCELLED");
        // 断言 inventoryReserved(INVENTORY_ONE_ID)为零。
        assertThat(inventoryReserved(INVENTORY_ONE_ID)).isZero();
        // 断言 jdbcTemplate.queryForObject("""等于 "SYSTEM"。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT actor_type FROM mall_order_status_log
                WHERE order_id = ? AND to_status = 'CANCELLED'
                """, String.class, ORDER_TIMEOUT_ID)).isEqualTo("SYSTEM");
        // 断言 jdbcTemplate.queryForObject("""等于 1。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT actor_user_id IS NULL FROM mall_order_status_log
                WHERE order_id = ? AND to_status = 'CANCELLED'
                """, Boolean.class, ORDER_TIMEOUT_ID)).isTrue();
        // 断言 countReleaseLogs(ORDER_TIMEOUT_ID)等于 1。
        assertThat(countReleaseLogs(ORDER_TIMEOUT_ID)).isEqualTo(1);

        // 断言 lifecycleService.expirePending(等于 1。
        assertThat(lifecycleService.expirePending(
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                ORDER_TIMEOUT_ID, Instant.now().minus(Duration.ofMinutes(30)))).isFalse();
        // 断言 countReleaseLogs(ORDER_TIMEOUT_ID)等于 1。
        assertThat(countReleaseLogs(ORDER_TIMEOUT_ID)).isEqualTo(1);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 并发执行真实支付与超时关闭，要求只有一个结果提交。
    void realConcurrentPaymentAndTimeoutHaveOneCommittedWinner() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_RACE_ID, OWNER_ID, "PENDING_PAYMENT", 0);
        // 插入订单库存预留，供释放幂等性验证。
        insertReservation(ORDER_RACE_ID, WAREHOUSE_ONE_ID, INVENTORY_ONE_ID, 2, 2, 404);
        // 更新订单的 指定状态字段，构造当前测试需要的状态或故障条件。
        jdbcTemplate.update("""
                UPDATE mall_order
                SET created_at = DATE_SUB(CURRENT_TIMESTAMP(3), INTERVAL 31 MINUTE)
                WHERE id = ?
                """, ORDER_RACE_ID);

        // 创建场景所需线程池，支持受控并发或心跳调度。
        ExecutorService executor = Executors.newFixedThreadPool(2);
        // 创建并发信号闩以固定测试交错顺序。
        CountDownLatch start = new CountDownLatch(1);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
            var timeout = executor.submit(() -> {
                // 在指定超时内等待并发屏障或业务条件成立。
                start.await();
                // 返回lifecycleService.expirePending(，供场景后续操作或断言复用。
                return lifecycleService.expirePending(
                        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                        ORDER_RACE_ID, Instant.now().minus(Duration.ofMinutes(30)));
            });
            // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
            var payment = executor.submit(() -> {
                // 在指定超时内等待并发屏障或业务条件成立。
                start.await();
                // 返回mockMvc.perform(post("/api/v1/payments/mock-pay")，供场景后续操作或断言复用。
                return mockMvc.perform(post("/api/v1/payments/mock-pay")
                                .with(customer(OWNER_ID, "order:pay-own"))
                                // 设置幂等键，验证重放与不同负载冲突的处理。
                                .header("Idempotency-Key", "lifecycle-timeout-race")
                                // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                                .contentType(MediaType.APPLICATION_JSON)
                                // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                                .content(paymentRequest(ORDER_RACE_ID)))
                        // 读取实际 Servlet 响应状态或正文，供后续并发结果或 JSON 断言。
                        .andReturn().getResponse().getStatus();
            });
            // 释放对应信号闩，让等待线程继续处理。
            start.countDown();

            // 在有限超时内取得异步结果，确保并发操作实际完成。
            boolean timeoutWon = timeout.get(10, TimeUnit.SECONDS);
            // 在有限超时内取得异步结果，确保并发操作实际完成。
            int paymentStatus = payment.get(10, TimeUnit.SECONDS);
            // 当 timeoutWon 成立时进入该场景分支。
            if (timeoutWon) {
                // 断言 paymentStatus等于 409。
                assertThat(paymentStatus).isEqualTo(409);
                // 断言 orderStatus(ORDER_RACE_ID)等于 "CANCELLED"。
                assertThat(orderStatus(ORDER_RACE_ID)).isEqualTo("CANCELLED");
                // 断言 countSuccessfulPayments(ORDER_RACE_ID)为零。
                assertThat(countSuccessfulPayments(ORDER_RACE_ID)).isZero();
                // 断言 inventoryReserved(INVENTORY_ONE_ID)为零。
                assertThat(inventoryReserved(INVENTORY_ONE_ID)).isZero();
            // 处理前一条件不成立的请求体、状态或故障路径。
            } else {
                // 断言 paymentStatus等于 201。
                assertThat(paymentStatus).isEqualTo(201);
                // 断言 orderStatus(ORDER_RACE_ID)等于 "PAID"。
                assertThat(orderStatus(ORDER_RACE_ID)).isEqualTo("PAID");
                // 断言 countSuccessfulPayments(ORDER_RACE_ID)等于 1。
                assertThat(countSuccessfulPayments(ORDER_RACE_ID)).isEqualTo(1);
                // 断言 inventoryReserved(INVENTORY_ONE_ID)等于 2。
                assertThat(inventoryReserved(INVENTORY_ONE_ID)).isEqualTo(2);
                // 断言 countReleaseLogs(ORDER_RACE_ID)为零。
                assertThat(countReleaseLogs(ORDER_RACE_ID)).isZero();
            }
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 请求中断测试线程池任务并关闭执行器。
            executor.shutdownNow();
        }
    }

    // 插入合成用户，作为订单或支付记录的所属方。
    // 参数 userId：所属用户主键；username：本场景传入的 String 类型参数。
    private void createUser(long userId, String username) {
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, '$2a$12$test-only-unused-hash', ?, 'ACTIVE')
                """, userId, username, username);
        // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, 1, NULL)
                """, userId);
    }

    // 插入商品目录和库存夹具，为预留及释放断言提供基数。
    private void insertCatalogAndInventory() {
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_LIFECYCLE_CATEGORY', 'Lifecycle category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        // 向商品写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-LIFECYCLE-PRODUCT', ?, 'Lifecycle product',
                        'ON_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID);
        // 向SKU写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status)
                VALUES (?, ?, 'TEST-LIFECYCLE-SKU', JSON_OBJECT('Color', 'Black'),
                        UNHEX(SHA2('lifecycle-sku', 256)), 99.90, 'ENABLED')
                """, SKU_ID, PRODUCT_ID);
        // 向仓库写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES (?, 'TEST-LIFECYCLE-W1', 'Lifecycle warehouse one', 'ENABLED'),
                       (?, 'TEST-LIFECYCLE-W2', 'Lifecycle warehouse two', 'ENABLED')
                """, WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        // 向库存写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty)
                VALUES (?, ?, ?, 10, 0), (?, ?, ?, 10, 0)
                """, INVENTORY_ONE_ID, WAREHOUSE_ONE_ID, SKU_ID,
                // 绑定本次调用的参数：INVENTORY_TWO_ID, WAREHOUSE_TWO_ID, SKU_ID；所属方、记录范围和预期值由当前场景明确给定。
                INVENTORY_TWO_ID, WAREHOUSE_TWO_ID, SKU_ID);
    }

    // 插入给定所属方、状态与版本的订单夹具。
    // 参数 orderId：被操作的订单主键；userId：所属用户主键；status：预期状态或记录的业务状态；version：预期业务版本或配置版本。
    private void insertOrder(long orderId, long userId, String status, int version) {
        // 保存 paid，供后续测试步骤使用。
        boolean paid = !"PENDING_PAYMENT".equals(status) && !"CANCELLED".equals(status);
        // 向订单写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_order
                  (id, order_no, user_id, status, subtotal, discount_amount,
                   shipping_fee, payable_amount, paid_amount, idempotency_key,
                   request_hash, preview_token_hash, source, paid_at, version)
                VALUES (?, ?, ?, ?, 99.90, 0.00, 0.00, 99.90, ?, ?,
                        UNHEX(SHA2(?, 256)), UNHEX(SHA2(?, 256)), 'WEB',
                        CASE WHEN ? THEN CURRENT_TIMESTAMP(3) ELSE NULL END, ?)
                """, orderId, "O" + orderId, userId, status, paid ? "99.90" : "0.00",
                // 补充当前合成请求、断言或证据的文本参数。
                "lifecycle-order-" + orderId, "request-" + orderId,
                // 补充当前合成请求、断言或证据的文本参数。
                "preview-" + orderId, paid, version);
    }

    // 插入订单库存预留，供释放幂等性验证。
    // 参数 orderId：被操作的订单主键；warehouseId：库存所属仓库主键；inventoryId：需要核对预留的库存主键；orderQuantity：本场景传入的 int 类型参数；totalReserved：库存前置预留总量；logSuffix：本场景传入的 long 类型参数。
    private void insertReservation(
            // 补充该方法的身份、资源、内容或预期结果参数，限定辅助操作的输入。
            long orderId,
            // 补充该方法的身份、资源、内容或预期结果参数，限定辅助操作的输入。
            long warehouseId,
            // 补充该方法的身份、资源、内容或预期结果参数，限定辅助操作的输入。
            long inventoryId,
            // 补充该方法的身份、资源、内容或预期结果参数，限定辅助操作的输入。
            int orderQuantity,
            // 补充该方法的身份、资源、内容或预期结果参数，限定辅助操作的输入。
            int totalReserved,
            // 补充该方法的身份、资源、内容或预期结果参数，限定辅助操作的输入。
            long logSuffix) {
        // 更新库存的 reserved_qty = ?，构造当前测试需要的状态或故障条件。
        jdbcTemplate.update("UPDATE mall_inventory SET reserved_qty = ? WHERE id = ?",
                // 绑定本次调用的参数：totalReserved, inventoryId；所属方、记录范围和预期值由当前场景明确给定。
                totalReserved, inventoryId);
        // 向库存流水写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'RESERVE', ?, 0, ?, 10, 10, 0, ?,
                        'Lifecycle test reservation', ?, ?)
                """, 9_821_000_000_001_000L + logSuffix, warehouseId, SKU_ID, orderId,
                // 补充当前合成请求、断言或证据的文本参数。
                "TEST-RESERVE-" + logSuffix, orderQuantity, orderQuantity, OWNER_ID, TRACE_ID);
    }

    // 构造具有指定用户主键和权限的测试认证信息。
    // 参数 userId：所属用户主键；permissions：测试主体授予的操作权限集合。
    private org.springframework.test.web.servlet.request.RequestPostProcessor customer(
            // 补充该方法的身份、资源、内容或预期结果参数，限定辅助操作的输入。
            long userId,
            // 接收可变数量的操作权限，组合认证成功但操作授权不同的测试主体。
            String... permissions) {
        // 创建可追加的场景结果集合。
        List<GrantedAuthority> authorities = new ArrayList<>();
        // 构造明确的测试权限，验证接口是否要求对应操作授权。
        authorities.add(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
        // 逐个处理 当前权限集合，验证每条记录或等待每个并发结果。
        for (String permission : permissions) {
            // 构造明确的测试权限，验证接口是否要求对应操作授权。
            authorities.add(new SimpleGrantedAuthority(permission));
        }
        // 返回jwt()，供场景后续操作或断言复用。
        return jwt()
                // 为当前测试依赖提供回调，在实际调用时按本场景设定处理参数和结果。
                .jwt(token -> token.subject(Long.toUnsignedString(userId)))
                // 把给定操作权限绑定到测试认证，分别检验有权与无权路径。
                .authorities(authorities);
    }

    // 从数据库读取订单状态，用实际提交结果验证接口操作是否生效。
    // 参数 orderId：被操作的订单主键。
    private String orderStatus(long orderId) {
        // 返回jdbcTemplate.queryForObject(，供场景后续操作或断言复用。
        return jdbcTemplate.queryForObject(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT status FROM mall_order WHERE id = ?", String.class, orderId);
    }

    // 读取库存当前预留量，核对取消或超时释放结果。
    // 参数 inventoryId：需要核对预留的库存主键。
    private int inventoryReserved(long inventoryId) {
        // 返回jdbcTemplate.queryForObject(，供场景后续操作或断言复用。
        return jdbcTemplate.queryForObject(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT reserved_qty FROM mall_inventory WHERE id = ?", Integer.class, inventoryId);
    }

    // 统计订单对应库存释放流水。
    // 参数 orderId：被操作的订单主键。
    private int countReleaseLogs(long orderId) {
        // 返回jdbcTemplate.queryForObject("""，供场景后续操作或断言复用。
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE order_id = ? AND biz_type = 'RELEASE'
                """, Integer.class, orderId);
    }

    // 统计订单指定状态的变更流水。
    // 参数 orderId：被操作的订单主键；status：预期状态或记录的业务状态。
    private int countStatusLogs(long orderId, String status) {
        // 返回jdbcTemplate.queryForObject("""，供场景后续操作或断言复用。
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order_status_log
                WHERE order_id = ? AND to_status = ? AND accepted = 1
                """, Integer.class, orderId, status);
    }

    // 统计订单成功支付记录，检查并发胜者唯一。
    // 参数 orderId：被操作的订单主键。
    private int countSuccessfulPayments(long orderId) {
        // 返回jdbcTemplate.queryForObject("""，供场景后续操作或断言复用。
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_payment
                WHERE order_id = ? AND status = 'SUCCESS'
                """, Integer.class, orderId);
    }

    // 构造模拟支付请求，固定订单标识和支付结果。
    // 参数 orderId：被操作的订单主键。
    private String paymentRequest(long orderId) {
        // 返回"{\"orderId\":\"" + Long.toUnsignedString(orderId)，供场景后续操作或断言复用。
        return "{\"orderId\":\"" + Long.toUnsignedString(orderId)
                // 补充当前表达式的条件或值，使该测试分支与前面的业务状态对应。
                + "\",\"result\":\"SUCCESS\"}";
    }

    // 将合成测试值编码为 Base64 安全配置字符串。
    // 参数 value：本次设置或核对的目标值。
    private static String base64(String value) {
        // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
