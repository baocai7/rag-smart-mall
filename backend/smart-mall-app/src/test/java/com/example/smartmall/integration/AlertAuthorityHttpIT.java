package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 匹配 Mockito 调用参数，使故障探针覆盖目标服务调用。
import static org.mockito.ArgumentMatchers.any;
// 匹配任意整数参数，用于仓储故障探针。
import static org.mockito.ArgumentMatchers.anyInt;
// 在真实方法边界插入撤权或故障逻辑，验证并发授权与回滚。
import static org.mockito.Mockito.doAnswer;
// 引入 doCallRealMethod，为本场景提供断言或故障探针支持。
import static org.mockito.Mockito.doCallRealMethod;

// 引入 JdbcAlertEventRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.admin.infrastructure.JdbcAlertEventRepository;
// 引入 RbacCache 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.auth.domain.RbacCache;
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
// 引入 LocalDateTime，为本场景提供所需的运行或测试能力。
import java.time.LocalDateTime;
// 保存有序请求、消息或断言数据。
import java.util.ArrayList;
// 按插入顺序保存请求字段与报告事实。
import java.util.LinkedHashMap;
// 表达有序业务数据或请求观测集合。
import java.util.List;
// 表达请求字段、响应证据或测试数据映射。
import java.util.Map;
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
 * Execution needs approval for new isolated MySQL/Redis containers, synthetic fixture
 * changes and their Testcontainers cleanup. Spies delegate actual JDBC operations and
 * coordinate committed revocation only; they never return invented business results.
 */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "spring.datasource.hikari.maximum-pool-size=3", "spring.datasource.hikari.minimum-idle=3",
        "spring.datasource.hikari.connection-timeout=500", "smart-mall.security.rbac.cache-ttl=10m",
        "smart-mall.search.product-cleanup.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false", "smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.infrastructure.minio.access-key=synthetic", "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=",
        "spring.elasticsearch.uris=http://127.0.0.1:1", "management.health.elasticsearch.enabled=false",
        "spring.data.redis.repositories.enabled=false", "spring.data.redis.ssl.enabled=false",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 提供测试用 PII 加密或摘要材料。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk="
})
// 本集成测试预热 JWT 和权限缓存后变更数据库授权，验证告警读取、动作及审计角色仍以当前授权为准。
class AlertAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    private static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    private static final String PASSWORD = "SyntheticAlerts955001!";
    // 定义管理员场景常量，为后续业务输入与断言提供稳定基准。
    private static final long ADMIN = 955001, CUSTOM = 955002, CUSTOMER = 955003, COLD = 955004, HOLDER = 955005;
    // 定义CUSTOM角色场景常量，为后续业务输入与断言提供稳定基准。
    private static final long CUSTOM_ROLE = 955101, SPARE_ROLE = 955102;
    // 定义CUSTOM告警场景常量，为后续业务输入与断言提供稳定基准。
    private static final long CUSTOM_ALERT = 955201, ADMIN_ALERT = 955202, RACE_ALERT = 955203;
    // 定义角色场景常量，为后续业务输入与断言提供稳定基准。
    private static final String ROLE = "ZZ_ALERT_OPERATOR";
    // 定义REVOKED权限场景常量，为后续业务输入与断言提供稳定基准。
    private static final String REVOKED_PERMISSION = "synthetic:alert:955001-revoked";

    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withDatabaseName("alert_authority_http_it")
            .withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(name -> false).withExposedPorts(6379);

    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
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
    @MockitoSpyBean JdbcAlertEventRepository alerts;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    private final List<Map<String, Object>> observations = new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    private final Map<String, Object> facts = new LinkedHashMap<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    private boolean completed;

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(120)
    // 预热 JWT 和权限缓存后变更数据库授权，验证告警读取、动作及审计角色仍以当前授权为准。
    void currentDatabaseGrantsGovernWarmJwtReadsActionsAndActualAuditRole() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin = login(ADMIN), custom = login(CUSTOM), customer = login(CUSTOMER), cold = login(COLD);
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        request("anonymous-list", null, "GET", base(), 401);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request("customer-list", customer, "GET", base(), 403);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request("customer-ack", customer, "POST", action(CUSTOM_ALERT, "acknowledgement"), 403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("warm-administrator-list", admin, "GET", base(), 200);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("explicit-permission-custom-role-list", custom, "GET", base(), 200);
        // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
        warm(ADMIN, "PLATFORM_ADMIN");
        // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
        warm(CUSTOM, ROLE);

        // 直接改变测试用户的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=?", CUSTOM);
        // 使用失效或无权身份调用告警读取和动作，确认当前权限拒绝并且状态不变。
        try { rejected("disabled-user", custom); }
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally { jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=?", CUSTOM); }
        // 直接改变测试用户的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_user SET deleted_at=CURRENT_TIMESTAMP(3) WHERE id=?", CUSTOM);
        // 使用失效或无权身份调用告警读取和动作，确认当前权限拒绝并且状态不变。
        try { rejected("soft-deleted-user", custom); }
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally { jdbc.update("UPDATE sys_user SET deleted_at=NULL WHERE id=?", CUSTOM); }
        // 直接改变角色定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE id=?", CUSTOM_ROLE);
        // 使用失效或无权身份调用告警读取和动作，确认当前权限拒绝并且状态不变。
        try { rejected("disabled-authorizing-role", custom); }
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally { jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE id=?", CUSTOM_ROLE); }

        // 保存顾客令牌角色，供后续步骤读取、传递或核对本次业务结果。
        long customerRole = roleId("CUSTOMER");
        // 修改数据库中的当前授权，验证已签发 JWT 或缓存不能绕过权限变化。
        jdbc.update("UPDATE sys_user_role SET role_id=? WHERE user_id=? AND role_id=?", customerRole, CUSTOM, CUSTOM_ROLE);
        // 使用失效或无权身份调用告警读取和动作，确认当前权限拒绝并且状态不变。
        try { rejected("removed-user-role-mapping", custom); }
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally { jdbc.update("UPDATE sys_user_role SET role_id=? WHERE user_id=? AND role_id=?", CUSTOM_ROLE, CUSTOM, customerRole); }
        // 直接改变角色与权限的关联的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_role_permission SET role_id=? WHERE role_id=?", SPARE_ROLE, CUSTOM_ROLE);
        // 使用失效或无权身份调用告警读取和动作，确认当前权限拒绝并且状态不变。
        try { rejected("removed-role-permission-mapping", custom); }
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally { jdbc.update("UPDATE sys_role_permission SET role_id=? WHERE role_id=?", CUSTOM_ROLE, SPARE_ROLE); }
        // 撤销本场景数据库授权，让后续同一令牌请求验证当前权限。
        revokePermission();
        // 使用失效或无权身份调用告警读取和动作，确认当前权限拒绝并且状态不变。
        try { rejected("renamed-current-permission", custom); }
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally { restorePermission(); }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("same-jwt-after-grant-restoration", custom, "GET", base(), 200);

        // 保存管理员令牌角色，供后续步骤读取、传递或核对本次业务结果。
        long adminRole = roleId("PLATFORM_ADMIN");
        // 修改数据库中的当前授权，验证已签发 JWT 或缓存不能绕过权限变化。
        jdbc.update("UPDATE sys_user_role SET user_id=? WHERE user_id=? AND role_id=?", HOLDER, ADMIN, adminRole);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
            warm(ADMIN, "PLATFORM_ADMIN");
            // 使用失效或无权身份调用告警读取和动作，确认当前权限拒绝并且状态不变。
            rejected("cached-admin-current-database-customer-only", admin);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 修改数据库中的当前授权，验证已签发 JWT 或缓存不能绕过权限变化。
            jdbc.update("UPDATE sys_user_role SET user_id=? WHERE user_id=? AND role_id=?", ADMIN, HOLDER, adminRole);
        }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("same-admin-jwt-after-restoration", admin, "GET", base(), 200);

        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var customAck = request("custom-role-can-acknowledge", custom, "POST", action(CUSTOM_ALERT, "acknowledgement"), 200);
        // 读取指定业务对象和动作的审计记录，核对当前执行人的真实角色与关联请求。
        audit(CUSTOM_ALERT, CUSTOM, ROLE, "ALERT_ACKNOWLEDGED", customAck);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var customClose = request("custom-role-can-close", custom, "POST", action(CUSTOM_ALERT, "closure"), 200);
        // 读取指定业务对象和动作的审计记录，核对当前执行人的真实角色与关联请求。
        audit(CUSTOM_ALERT, CUSTOM, ROLE, "ALERT_CLOSED", customClose);
        // 核对当前权限读取器的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(rbac.find(ADMIN).orElseThrow().roles()).contains("CUSTOMER", "PLATFORM_ADMIN");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var adminAck = request("multi-role-admin-acknowledgement-audit", admin, "POST", action(ADMIN_ALERT, "acknowledgement"), 200);
        // 读取指定业务对象和动作的审计记录，核对当前执行人的真实角色与关联请求。
        audit(ADMIN_ALERT, ADMIN, "PLATFORM_ADMIN", "ALERT_ACKNOWLEDGED", adminAck);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var adminClose = request("multi-role-admin-closure-audit", admin, "POST", action(ADMIN_ALERT, "closure"), 200);
        // 读取指定业务对象和动作的审计记录，核对当前执行人的真实角色与关联请求。
        audit(ADMIN_ALERT, ADMIN, "PLATFORM_ADMIN", "ALERT_CLOSED", adminClose);

        // 撤销本场景数据库授权，让后续同一令牌请求验证当前权限。
        revokeAfterRead(custom);
        // 撤销本场景数据库授权，让后续同一令牌请求验证当前权限。
        revokeAfterAcknowledgement(custom);
        // 撤销本场景数据库授权，让后续同一令牌请求验证当前权限。
        revokeAfterClosure(custom);

        // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
        warm(ADMIN, "PLATFORM_ADMIN");
        // 使该用户的授权缓存失效，确认下一次请求重新读取当前数据库权限。
        rbac.invalidate(COLD);
        // 断言当前权限读取器为空，确认无匹配数据或不应暴露业务结果。
        assertThat(rbac.find(COLD)).isEmpty();
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try (var one = pool.getConnection(); var two = pool.getConnection(); var three = pool.getConnection()) {
            // 核对one的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(one.isClosed() || two.isClosed() || three.isClosed()).isFalse();
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            request("warm-rbac-current-db-unavailable", admin, "GET", base(), 503);
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            request("warm-rbac-action-db-unavailable", admin, "POST", action(RACE_ALERT, "acknowledgement"), 503);
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            request("cold-rbac-db-unavailable", cold, "GET", base(), 503);
        }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("warm-rbac-db-recovery", admin, "GET", base(), 200);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("cold-rbac-db-recovery", cold, "GET", base(), 200);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertState(RACE_ALERT, "CLOSED", 2);
        // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='ALERT_EVENT'", Integer.class)).isEqualTo(6);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for (String table : List.of("ai_chat_message", "ai_trace", "ops_index_job", "ops_outbox_event"))
            // 断言数据库事实：统计场景数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class)).as(table).isZero();
        // 把successful告警Audits写入校验报告，供统一验收核对。
        facts.put("successfulAlertAudits", 6);
        // 把applicationHTTP请求记录IncludingLogins写入校验报告，供统一验收核对。
        facts.put("applicationHttpRequestsIncludingLogins", observations.size());
        // 把模型请求记录写入校验报告，供统一验收核对。
        facts.put("modelRequests", 0);
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        completed = true;
    }

    // 使用失效或无权身份调用告警读取和动作，确认当前权限拒绝并且状态不变。
    private void rejected(String name, String token) throws Exception {
        // 预热该用户的权限缓存，随后复用同一身份验证实时撤权仍然生效。
        warm(name.startsWith("cached-admin-") ? ADMIN : CUSTOM,
                name.startsWith("cached-admin-") ? "PLATFORM_ADMIN" : ROLE);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request(name + "-list", token, "GET", base(), 403);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request(name + "-acknowledge", token, "POST", action(CUSTOM_ALERT, "acknowledgement"), 403);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request(name + "-close", token, "POST", action(CUSTOM_ALERT, "closure"), 403);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertState(CUSTOM_ALERT, "OPEN", 0);
        // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT acknowledged_by FROM ops_alert_event WHERE id=?", Long.class, CUSTOM_ALERT)).isNull();
        // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, CUSTOM_ALERT)).isNull();
        // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT closed_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, CUSTOM_ALERT)).isNull();
    }

    // 撤销变更后读取，构造已签发令牌与当前数据库授权不一致的场景。
    private void revokeAfterRead(String token) throws Exception {
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        AtomicBoolean once = new AtomicBoolean(true);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(invocation -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = invocation.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (once.compareAndSet(true, false)) independentRevocation("read");
            // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
            return result;
        // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
        }).when(alerts).find(any(), any(), any(), anyInt());
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
            request("committed-revocation-after-real-list-read", token, "GET", base(), 403);
            // 核对仅触发一次的故障开关的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(once).isFalse();
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复本场景数据库授权，让后续同一令牌请求验证当前权限。
            restorePermission();
            // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
            doCallRealMethod().when(alerts).find(any(), any(), any(), anyInt());
        }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("list-after-read-revocation-recovery", token, "GET", base(), 200);
    }

    // 撤销变更后Acknowledgement，构造已签发令牌与当前数据库授权不一致的场景。
    private void revokeAfterAcknowledgement(String token) throws Exception {
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        AtomicBoolean once = new AtomicBoolean(true);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(invocation -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = invocation.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (once.compareAndSet(true, false)) {
                // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
                assertState(RACE_ALERT, "ACKNOWLEDGED", 0);
                // 通过独立线程和自动提交连接撤销数据库授权，确保撤权先于业务最终检查提交。
                independentRevocation("acknowledgement");
            }
            // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
            return result;
        // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
        }).when(alerts).acknowledge(RACE_ALERT, CUSTOM);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
            request("committed-revocation-after-real-ack-write", token, "POST", action(RACE_ALERT, "acknowledgement"), 403);
            // 核对仅触发一次的故障开关的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(once).isFalse();
            // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
            assertState(RACE_ALERT, "OPEN", 0);
            // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
            assertThat(jdbc.queryForObject("SELECT acknowledged_by FROM ops_alert_event WHERE id=?", Long.class, RACE_ALERT)).isNull();
            // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
            assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, RACE_ALERT)).isNull();
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复本场景数据库授权，让后续同一令牌请求验证当前权限。
            restorePermission();
            // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
            doCallRealMethod().when(alerts).acknowledge(RACE_ALERT, CUSTOM);
        }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var recovered = request("ack-after-committed-revocation-recovery", token, "POST", action(RACE_ALERT, "acknowledgement"), 200);
        // 读取指定业务对象和动作的审计记录，核对当前执行人的真实角色与关联请求。
        audit(RACE_ALERT, CUSTOM, ROLE, "ALERT_ACKNOWLEDGED", recovered);
    }

    // 撤销变更后Closure，构造已签发令牌与当前数据库授权不一致的场景。
    private void revokeAfterClosure(String token) throws Exception {
        // 查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
        LocalDateTime acknowledgedAt = jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, RACE_ALERT);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        AtomicBoolean once = new AtomicBoolean(true);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(invocation -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = invocation.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (once.compareAndSet(true, false)) {
                // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
                assertState(RACE_ALERT, "CLOSED", 1);
                // 通过独立线程和自动提交连接撤销数据库授权，确保撤权先于业务最终检查提交。
                independentRevocation("closure");
            }
            // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
            return result;
        // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
        }).when(alerts).close(RACE_ALERT);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
            request("committed-revocation-after-real-close-write", token, "POST", action(RACE_ALERT, "closure"), 403);
            // 核对仅触发一次的故障开关的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(once).isFalse();
            // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
            assertState(RACE_ALERT, "ACKNOWLEDGED", 1);
            // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
            assertThat(jdbc.queryForObject("SELECT closed_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, RACE_ALERT)).isNull();
            // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
            assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=?", LocalDateTime.class, RACE_ALERT)).isEqualTo(acknowledgedAt);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复本场景数据库授权，让后续同一令牌请求验证当前权限。
            restorePermission();
            // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
            doCallRealMethod().when(alerts).close(RACE_ALERT);
        }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var recovered = request("close-after-committed-revocation-recovery", token, "POST", action(RACE_ALERT, "closure"), 200);
        // 读取指定业务对象和动作的审计记录，核对当前执行人的真实角色与关联请求。
        audit(RACE_ALERT, CUSTOM, ROLE, "ALERT_CLOSED", recovered);
    }

    // 通过独立线程和自动提交连接撤销数据库授权，确保撤权先于业务最终检查提交。
    private void independentRevocation(String phase) throws Exception {
        // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
        // 在独立线程执行授权变更，等待提交后让业务事务检查最新数据库权限。
        CompletableFuture.runAsync(() -> {
            // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
            try (var connection = pool.getConnection(); var statement = connection.prepareStatement(
                    "UPDATE sys_permission SET permission_code=? WHERE permission_code='alert:manage'")) {
                // 确认独立连接自动提交，使权限撤销不会随业务事务一起回滚。
                assertThat(connection.getAutoCommit()).isTrue();
                // 限制独立撤权 SQL 的执行时间，避免并发授权测试无限等待。
                statement.setQueryTimeout(2);
                // 为独立撤权 SQL 绑定用户或权限参数，使授权变化仅影响当前测试对象。
                statement.setString(1, REVOKED_PERMISSION);
                // 核对statement与预期一致，检查业务状态或持久化结果是否按约定变化。
                assertThat(statement.executeUpdate()).isEqualTo(1);
            // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
            } catch (java.sql.SQLException exception) {
                // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
                throw new IllegalStateException("Synthetic alert permission revocation failed.", exception);
            }
        // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
        }).get(5, TimeUnit.SECONDS);
        // 把IndependentRevocationCommitted写入校验报告，供统一验收核对。
        facts.put(phase + "IndependentRevocationCommitted", true);
    }

    // 撤销权限，构造已签发令牌与当前数据库授权不一致的场景。
    private void revokePermission() {
        // 断言数据库事实：修改数据库中的当前授权，验证已签发 JWT 或缓存不能绕过权限变化。
        assertThat(jdbc.update("UPDATE sys_permission SET permission_code=? WHERE permission_code='alert:manage'", REVOKED_PERMISSION)).isEqualTo(1);
    }
    // 恢复权限，让故障后的正常路径能够继续验证。
    private void restorePermission() {
        // 修改数据库中的当前授权，验证已签发 JWT 或缓存不能绕过权限变化。
        jdbc.update("UPDATE sys_permission SET permission_code='alert:manage' WHERE permission_code=?", REVOKED_PERMISSION);
    }
    // 提取或构造数据库角色标识，供后续业务断言准确定位当前场景数据。
    private long roleId(String code) {
        // 查询角色定义的实际数据，供接口结果或业务状态断言使用。
        return jdbc.queryForObject("SELECT id FROM sys_role WHERE role_code=?", Long.class, code);
    }
    // 预热指定用户的授权缓存，随后通过撤权场景确认缓存不会扩大权限。
    private void warm(long user, String role) {
        // 保存缓存中的授权快照，供后续步骤读取、传递或核对本次业务结果。
        var cached = rbac.find(user).orElseThrow();
        // 核对缓存中的授权快照的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(cached.roles()).contains(role);
        // 核对缓存中的授权快照的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(cached.permissions()).contains("alert:manage");
    }
    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    private void fixtures() {
        // 插入角色定义夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (?,?,'Synthetic alert role','ACTIVE'),(?,'ZZ_ALERT_SPARE','Synthetic spare role','ACTIVE')",
                CUSTOM_ROLE, ROLE, SPARE_ROLE);
        // 写入角色与权限关联，恢复或准备场景需要的数据库授权。
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT ?,id FROM sys_permission WHERE permission_code='alert:manage'", CUSTOM_ROLE);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for (long id : List.of(ADMIN, CUSTOM, CUSTOMER, COLD, HOLDER)) {
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic alert authority','ACTIVE')",
                    // 对合成测试密码生成真实编码摘要，使登录经过应用正常认证流程。
                    id, "alert_authority_" + id, encoder.encode(PASSWORD));
            // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
            if (id != HOLDER) {
                // 保存数据库角色，供后续步骤读取、传递或核对本次业务结果。
                long role = id == CUSTOM ? CUSTOM_ROLE : roleId(id == CUSTOMER ? "CUSTOMER" : "PLATFORM_ADMIN");
                // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
                jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (?,?)", id, role);
            }
        }
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='CUSTOMER'", ADMIN);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for (long id : List.of(CUSTOM_ALERT, ADMIN_ALERT, RACE_ALERT))
            // 插入ops_alert_event夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO ops_alert_event(id,alert_code,severity,component,summary) VALUES (?,'SYNTHETIC_AUTHORITY','WARNING','MYSQL','Synthetic operational alert')", id);
    }

    // 核对数据库中的业务状态与版本，验证成功写入及失败回滚。
    private void assertState(long alertId, String expected, int audits) {
        // 断言数据库事实：读取ops_alert_event的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_alert_event WHERE id=?", String.class, alertId)).isEqualTo(expected);
        // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='ALERT_EVENT' AND target_id=?", Integer.class,
                Long.toString(alertId))).isEqualTo(audits);
    }
    // 读取指定业务对象和动作的审计记录，核对当前执行人的真实角色与关联请求。
    private void audit(long alertId, long actor, String role, String action, HttpResponse<String> response) {
        // 查询操作审计日志的实际数据，供接口结果或业务状态断言使用。
        var rows = jdbc.queryForList("SELECT actor_user_id,actor_role_code,trace_id,result_code FROM sys_audit_log WHERE target_type='ALERT_EVENT' AND target_id=? AND action_code=?",
                Long.toString(alertId), action);
        // 核对数据库结果行的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(rows).hasSize(1);
        // 核对本次业务结果与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(((Number) rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(actor);
        // 核对 HTTP 响应头，验证会话绑定、幂等回放或内容类型等协议约定。
        assertThat(rows.getFirst()).containsEntry("actor_role_code", role).containsEntry("result_code", "SUCCESS")
                .containsEntry("trace_id", response.headers().firstValue("X-Trace-Id").orElseThrow());
    }
    // 构造初始修订或接口前缀，让本场景请求或 Redis 检查绑定到指定业务对象。
    private String base() { return "/api/v1/admin/platform/alerts"; }
    // 封装操作的业务调用与数据读取，供场景组合真实接口并检查响应。
    private String action(long id, String operation) { return base() + "/" + id + "/" + operation; }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    private String login(long id) throws Exception {
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        var body = JSON.writeValueAsString(Map.of("account", "alert_authority_" + id, "password", PASSWORD));
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/login"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case", "login-" + id, "status", response.statusCode()));
        // 断言 HTTP 200，确认成功返回业务结果。
        assertThat(response.statusCode()).as("synthetic login status").isEqualTo(200);
        // 从登录响应中提取访问令牌，供后续请求携带认证身份。
        return data(response).path("accessToken").asText();
    }
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    private JsonNode data(HttpResponse<String> response) throws Exception { return JSON.readTree(response.body()).path("data"); }
    // 封装HTTP 请求的业务调用与数据读取，供场景组合真实接口并检查响应。
    private HttpResponse<String> request(String name, String token, String method, String path, int expected) throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(10));
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response = http.send(builder.method(method, HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case", name, "status", response.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(response.statusCode()).as(name).isEqualTo(expected);
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain("SQLSTATE", "jdbc:", "password_hash", "SELECT ", "UPDATE ", "INSERT ");
        // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
        if (expected >= 400) {
            // 保存业务编码，供后续步骤读取、传递或核对本次业务结果。
            String code = switch (expected) {
                // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
                case 401 -> "ERR-004";
                // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
                case 403 -> "ERR-003";
                // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
                case 503 -> "ERR-009";
                // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
                default -> throw new IllegalArgumentException("Unexpected synthetic error status.");
            };
            // 解析 JSON 并保存调用结果，供后续读取业务字段或构造断言。
            JsonNode result = JSON.readTree(response.body());
            // 核对 JSON 中的编码，确认实际业务数据符合本场景的期望值。
            assertThat(result.path("code").asText()).isEqualTo(code);
            // 核对 JSON 中的业务数据节点 / 业务数据节点，确认实际业务数据符合本场景的期望值。
            assertThat(result.path("data").isNull() || result.path("data").isMissingNode()).isTrue();
        }
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if (expected == 200) assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return response;
    }
    // 将本次测试的请求与业务事实归档到校验报告。
    @AfterEach void archiveRequests() throws Exception {
        // 确定本场景的报告或夹具路径，将测试证据保存到指定位置。
        Path output = Path.of(System.getProperty("smartmall.gate.alert-authority-output", "target/gates/alert-authority.json"));
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try (var stream = Files.newOutputStream(output, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
            JSON.writerWithDefaultPrettyPrinter().writeValue(stream, Map.of(
                    "generatedAt", Instant.now().toString(), "completed", completed, "requests", observations, "facts", facts,
                    "scope", "Real local login/JWT, warm Redis RBAC, current MySQL grants, real alert writes and independent committed revocation",
                    "limitations", "Synthetic isolated data; coordinated single-process timing and pool exhaustion, no real DB disconnection, formal provider, UI, multi-instance or system acceptance"));
        }
    }
}
