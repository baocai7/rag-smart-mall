// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Spring 认证与权限支持。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.ArrayList;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.List;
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
// 验证支付记录与订单状态流转的集成行为。
class PaymentIT {

    // 从测试上下文注入faultDataSource。
    @Autowired private javax.sql.DataSource faultDataSource;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    // 保存 faultRepository，供后续测试步骤使用。
    private com.example.smartmall.trade.infrastructure.JdbcPaymentRepository faultRepository;

    // 保存 OWNER_ID 业务标识，供本类场景共享。
    private static final long OWNER_ID = 9_820_000_000_000_001L;
    // 保存 OTHER_OWNER_ID 业务标识，供本类场景共享。
    private static final long OTHER_OWNER_ID = 9_820_000_000_000_002L;
    // 保存 ORDER_SUCCESS_ID 业务标识，供本类场景共享。
    private static final long ORDER_SUCCESS_ID = 9_820_000_000_000_101L;
    // 保存 ORDER_REPLAY_ID 业务标识，供本类场景共享。
    private static final long ORDER_REPLAY_ID = 9_820_000_000_000_102L;
    // 保存 ORDER_ATTEMPTS_ID 业务标识，供本类场景共享。
    private static final long ORDER_ATTEMPTS_ID = 9_820_000_000_000_103L;
    // 保存 ORDER_ILLEGAL_ID 业务标识，供本类场景共享。
    private static final long ORDER_ILLEGAL_ID = 9_820_000_000_000_104L;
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
            .withDatabaseName("smart_mall_payment_it")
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
    }

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 经过 Spring Servlet 链的测试客户端，供后续测试步骤使用。
    private MockMvc mockMvc;

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 jdbcTemplate，供后续测试步骤使用。
    private JdbcTemplate jdbcTemplate;

    // 在每个用例前准备隔离状态。
    @BeforeEach
    // 将测试用户、订单等状态恢复到本用例的已知起点。
    void resetState() {
        // 移除订单状态流水中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_order_status_log WHERE order_id BETWEEN ? AND ?",
                // 绑定本次调用的参数：ORDER_SUCCESS_ID, ORDER_ILLEGAL_ID；所属方、记录范围和预期值由当前场景明确给定。
                ORDER_SUCCESS_ID, ORDER_ILLEGAL_ID);
        // 移除支付记录中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_payment WHERE order_id BETWEEN ? AND ?",
                // 绑定本次调用的参数：ORDER_SUCCESS_ID, ORDER_ILLEGAL_ID；所属方、记录范围和预期值由当前场景明确给定。
                ORDER_SUCCESS_ID, ORDER_ILLEGAL_ID);
        // 移除订单中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_order WHERE id BETWEEN ? AND ?",
                // 绑定本次调用的参数：ORDER_SUCCESS_ID, ORDER_ILLEGAL_ID；所属方、记录范围和预期值由当前场景明确给定。
                ORDER_SUCCESS_ID, ORDER_ILLEGAL_ID);
        // 删除用户当前角色关联，模拟已签发 JWT 仍有效时的数据库撤权。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)",
                // 绑定本次调用的参数：OWNER_ID, OTHER_OWNER_ID；所属方、记录范围和预期值由当前场景明确给定。
                OWNER_ID, OTHER_OWNER_ID);
        // 移除用户账户中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?)", OWNER_ID, OTHER_OWNER_ID);
        // 插入合成用户，作为订单或支付记录的所属方。
        createUser(OWNER_ID, "payment-owner");
        // 插入合成用户，作为订单或支付记录的所属方。
        createUser(OTHER_OWNER_ID, "payment-other");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证支付请求必须登录、具备权限且携带合法幂等键。
    void requiresAuthenticationPermissionAndIdempotencyKey() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_SUCCESS_ID, OWNER_ID, "PENDING_PAYMENT", "99.90");

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isUnauthorized())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-004"。
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:read-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "payment-auth-1")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isForbidden())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-003"。
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isBadRequest())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证成功支付只推进所属订单，并能读取相应支付记录。
    void successfulPaymentTransitionsOwnedOrderAndCanBeRead() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_SUCCESS_ID, OWNER_ID, "PENDING_PAYMENT", "99.90");

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "payment-success-1")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isCreated())
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(header().string("Idempotent-Replayed", "false"))
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(header().string("Location",
                        // 补充当前合成请求、断言或证据的文本参数。
                        "/api/v1/orders/" + ORDER_SUCCESS_ID + "/payment"))
                // 核对响应 JSON 字段 $.data.orderId 的值为 Long.toString(ORDER_SUCCESS_ID。
                .andExpect(jsonPath("$.data.orderId").value(Long.toString(ORDER_SUCCESS_ID)))
                // 核对响应 JSON 字段 $.data.status 的值为 "SUCCESS"。
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                // 核对响应 JSON 字段 $.data.amount 的值为 "99.90"。
                .andExpect(jsonPath("$.data.amount").value("99.90"))
                // 核对响应 JSON 字段 $.data.responseCode 的值为 "MOCK_SUCCESS"。
                .andExpect(jsonPath("$.data.responseCode").value("MOCK_SUCCESS"))
                // 要求响应 $.data.paidAt 字段包含实际值。
                .andExpect(jsonPath("$.data.paidAt").isNotEmpty());

        // 断言 jdbcTemplate.queryForObject(等于 "PAID"。
        assertThat(jdbcTemplate.queryForObject(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_SUCCESS_ID))
                // 断言 上一行选定的业务结果等于 "PAID"。
                .isEqualTo("PAID");
        // 断言 jdbcTemplate.queryForObject(等于 "99.90"。
        assertThat(jdbcTemplate.queryForObject(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT paid_amount FROM mall_order WHERE id = ?", String.class, ORDER_SUCCESS_ID))
                // 断言 上一行选定的业务结果等于 "99.90"。
                .isEqualTo("99.90");
        // 断言 jdbcTemplate.queryForObject(等于 1。
        assertThat(jdbcTemplate.queryForObject(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT version FROM mall_order WHERE id = ?", Integer.class, ORDER_SUCCESS_ID))
                // 断言 上一行选定的业务结果等于 1。
                .isEqualTo(1);
        // 断言 jdbcTemplate.queryForObject("""等于 1。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order_status_log
                WHERE order_id = ? AND from_status = 'PENDING_PAYMENT'
                  AND to_status = 'PAID' AND accepted = 1
                """, Integer.class, ORDER_SUCCESS_ID)).isEqualTo(1);

        // 场景 /api/v1/orders/{orderId}/payment：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/orders/{orderId}/payment", ORDER_SUCCESS_ID)
                        .with(customer(OWNER_ID, "order:read-own")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.status 的值为 "SUCCESS"。
                .andExpect(jsonPath("$.data.status").value("SUCCESS"));

        // 场景 /api/v1/orders/{orderId}/payment：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/orders/{orderId}/payment", ORDER_SUCCESS_ID)
                        .with(customer(OTHER_OWNER_ID, "order:read-own")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isNotFound())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 在支付与订单写入后断开事务连接，验证整体回滚且同一幂等键可以恢复。
    void disconnectAfterPaymentAndOrderWritesRollsBackAndSameKeyCanRecover() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_SUCCESS_ID, OWNER_ID, "PENDING_PAYMENT", "99.90");
        // 创建原子故障开关。
        var armed = new java.util.concurrent.atomic.AtomicBoolean(true);
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        org.mockito.Mockito.doAnswer(call -> {
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if (armed.compareAndSet(true, false)) {
                // 断言 jdbcTemplate.queryForObject("SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_…等于 "PAID"。
                assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_SUCCESS_ID)).isEqualTo("PAID");
                // 断言 jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_payment WHERE order_id = ?", Integer.cl…等于 1。
                assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_payment WHERE order_id = ?", Integer.class, ORDER_SUCCESS_ID)).isEqualTo(1);
                // 中断当前真实 MySQL 事务连接，验证支付与订单写入能够一起回滚。
                com.example.smartmall.test.MySqlTransactionDisconnect.killCurrentTransaction(jdbcTemplate, faultDataSource);
            }
            // 返回call.callRealMethod()，供场景后续操作或断言复用。
            return call.callRealMethod();
        // 把故障回调绑定到指定的监视方法。
        }).when(faultRepository).insertStatusLog(org.mockito.ArgumentMatchers.any());
        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        var response = mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own")).header("Idempotency-Key", "payment-disconnect")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON).content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                // 核对响应 JSON 字段 $.code 的值为 "ERR-009"。
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ERR-009"))
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(header().string("Retry-After", "1")).andExpect(header().string("Cache-Control", "no-store"))
                // 读取实际 Servlet 响应状态或正文，供后续并发结果或 JSON 断言。
                .andReturn().getResponse().getContentAsString();
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        assertThat(response).doesNotContain("jdbc:mysql", "smart_mall_test", "Communications link", "HikariPool");
        // 断言 armed为假。
        assertThat(armed).isFalse();
        // 断言 jdbcTemplate.queryForObject("SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_…等于 "PENDING_PAYMENT"。
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_SUCCESS_ID)).isEqualTo("PENDING_PAYMENT");
        // 选取jdbcTemplate.queryForObject("SELECT paid_amount FROM mall_order WHERE id = ?", java.math.BigDe…作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbcTemplate.queryForObject("SELECT paid_amount FROM mall_order WHERE id = ?", java.math.BigDecimal.class, ORDER_SUCCESS_ID)).isEqualByComparingTo("0");
        // 断言 jdbcTemplate.queryForObject("SELECT version FROM mall_order WHERE id = ?", Integer.class, ORDE…为零。
        assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_order WHERE id = ?", Integer.class, ORDER_SUCCESS_ID)).isZero();
        // 断言 jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_payment WHERE order_id = ?", Integer.cl…为零。
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_payment WHERE order_id = ?", Integer.class, ORDER_SUCCESS_ID)).isZero();
        // 断言 jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE order_id = ?", I…为零。
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE order_id = ?", Integer.class, ORDER_SUCCESS_ID)).isZero();
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for (int i = 0; i < 2; i++) {
            // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
            mockMvc.perform(post("/api/v1/payments/mock-pay").with(customer(OWNER_ID, "order:pay-own"))
                            // 设置幂等键，验证重放与不同负载冲突的处理。
                            .header("Idempotency-Key", "payment-disconnect").contentType(MediaType.APPLICATION_JSON)
                            // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                            .content(paymentRequest(ORDER_SUCCESS_ID, "SUCCESS")))
                    // 核对当前 HTTP 状态与用例期望一致。
                    .andExpect(i == 0 ? status().isCreated() : status().isOk());
        }
        // 断言 jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_payment WHERE order_id = ?", Integer.cl…等于 1。
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_payment WHERE order_id = ?", Integer.class, ORDER_SUCCESS_ID)).isEqualTo(1);
        // 断言 jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE order_id = ?", I…等于 1。
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE order_id = ?", Integer.class, ORDER_SUCCESS_ID)).isEqualTo(1);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证相同幂等请求重放原结果，相同键但不同负载返回冲突。
    void sameRequestReplaysAndDifferentPayloadConflicts() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_REPLAY_ID, OWNER_ID, "PENDING_PAYMENT", "19.00");

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "payment-replay-1")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_REPLAY_ID, "FAILED")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isCreated())
                // 核对响应 JSON 字段 $.data.status 的值为 "FAILED"。
                .andExpect(jsonPath("$.data.status").value("FAILED"));

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "payment-replay-1")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_REPLAY_ID, "FAILED")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(header().string("Idempotent-Replayed", "true"))
                // 核对响应 JSON 字段 $.data.status 的值为 "FAILED"。
                .andExpect(jsonPath("$.data.status").value("FAILED"));

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "payment-replay-1")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_REPLAY_ID, "CANCELLED")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isConflict())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言 jdbcTemplate.queryForObject(等于 1。
        assertThat(jdbcTemplate.queryForObject(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT COUNT(*) FROM mall_payment WHERE order_id = ?",
                // 断言 上一行选定的业务结果等于 1。
                Integer.class, ORDER_REPLAY_ID)).isEqualTo(1);
        // 断言 jdbcTemplate.queryForObject(等于 "PENDING_PAYMENT"。
        assertThat(jdbcTemplate.queryForObject(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_REPLAY_ID))
                // 断言 上一行选定的业务结果等于 "PENDING_PAYMENT"。
                .isEqualTo("PENDING_PAYMENT");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证失败和取消支付保留记录，同时不把订单改为已支付。
    void failedAndCancelledAttemptsRemainAuditableWithoutPayingOrder() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_ATTEMPTS_ID, OWNER_ID, "PENDING_PAYMENT", "49.00");

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "payment-failed-1")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_ATTEMPTS_ID, "FAILED")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isCreated())
                // 核对响应 JSON 字段 $.data.status 的值为 "FAILED"。
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                // 要求响应不暴露 $.data.paidAt 字段。
                .andExpect(jsonPath("$.data.paidAt").doesNotExist());

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "payment-cancelled-1")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_ATTEMPTS_ID, "CANCELLED")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isCreated())
                // 核对响应 JSON 字段 $.data.status 的值为 "CANCELLED"。
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        // 断言 jdbcTemplate.queryForObject(等于 2。
        assertThat(jdbcTemplate.queryForObject(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT COUNT(*) FROM mall_payment WHERE order_id = ?",
                // 断言 上一行选定的业务结果等于 2。
                Integer.class, ORDER_ATTEMPTS_ID)).isEqualTo(2);
        // 断言 jdbcTemplate.queryForObject(等于 "PENDING_PAYMENT"。
        assertThat(jdbcTemplate.queryForObject(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_ATTEMPTS_ID))
                // 断言 上一行选定的业务结果等于 "PENDING_PAYMENT"。
                .isEqualTo("PENDING_PAYMENT");

        // 场景 /api/v1/orders/{orderId}/payment：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/orders/{orderId}/payment", ORDER_ATTEMPTS_ID)
                        .with(customer(OWNER_ID, "order:read-own")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.status 的值为 "CANCELLED"。
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证支付接口拒绝越权订单、非法状态与结果，并正确处理缺失支付记录。
    void rejectsForeignOrderIllegalStateInvalidResultAndMissingPayment() throws Exception {
        // 插入给定所属方、状态与版本的订单夹具。
        insertOrder(ORDER_ILLEGAL_ID, OWNER_ID, "PAID", "29.00");

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OTHER_OWNER_ID, "order:pay-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "payment-foreign-1")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_ILLEGAL_ID, "SUCCESS")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isNotFound())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "payment-illegal-state-1")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_ILLEGAL_ID, "SUCCESS")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isConflict())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-006"。
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 场景 /api/v1/payments/mock-pay：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(post("/api/v1/payments/mock-pay")
                        .with(customer(OWNER_ID, "order:pay-own"))
                        // 设置幂等键，验证重放与不同负载冲突的处理。
                        .header("Idempotency-Key", "payment-invalid-result-1")
                        // 将 MockMvc 请求体声明为 JSON，让真实参数解析与校验生效。
                        .contentType(MediaType.APPLICATION_JSON)
                        // 设置本次请求的业务 JSON，覆盖正常、非法或幂等重放输入。
                        .content(paymentRequest(ORDER_ILLEGAL_ID, "PROCESSING")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isBadRequest())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));

        // 场景 /api/v1/orders/{orderId}/payment：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/orders/{orderId}/payment", ORDER_ILLEGAL_ID)
                        .with(customer(OWNER_ID, "order:read-own")))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isNotFound())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));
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

    // 插入给定所属方、状态与版本的订单夹具。
    // 参数 orderId：被操作的订单主键；userId：所属用户主键；status：预期状态或记录的业务状态；amount：本场景传入的 String 类型参数。
    private void insertOrder(long orderId, long userId, String status, String amount) {
        // 保存 paidAmount，供后续测试步骤使用。
        String paidAmount = "PAID".equals(status) ? amount : "0.00";
        // 向订单写入已支付状态的合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_order
                  (id, order_no, user_id, status, subtotal, discount_amount,
                   shipping_fee, payable_amount, paid_amount, idempotency_key,
                   request_hash, preview_token_hash, source, paid_at)
                VALUES (?, ?, ?, ?, ?, 0.00, 0.00, ?, ?, ?,
                        UNHEX(SHA2(?, 256)), UNHEX(SHA2(?, 256)), 'WEB',
                        CASE WHEN ? = 'PAID' THEN CURRENT_TIMESTAMP(3) ELSE NULL END)
                """, orderId, "O" + orderId, userId, status, amount, amount, paidAmount,
                // 补充当前合成请求、断言或证据的文本参数。
                "order-payment-it-" + orderId,
                // 补充当前合成请求、断言或证据的文本参数。
                "request-" + orderId, "preview-" + orderId, status);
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

    // 构造模拟支付请求，固定订单标识和支付结果。
    // 参数 orderId：被操作的订单主键；result：调用返回结果。
    private String paymentRequest(long orderId, String result) {
        // 返回"{\"orderId\":\"" + Long.toUnsignedString(orderId)，供场景后续操作或断言复用。
        return "{\"orderId\":\"" + Long.toUnsignedString(orderId)
                // 补充当前表达式的条件或值，使该测试分支与前面的业务状态对应。
                + "\",\"result\":\"" + result + "\"}";
    }

    // 将合成测试值编码为 Base64 安全配置字符串。
    // 参数 value：本次设置或核对的目标值。
    private static String base64(String value) {
        // 返回合成测试值的 Base64 编码。
        return java.util.Base64.getEncoder().encodeToString(
                // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
                value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
