package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 匹配 Mockito 调用参数，使故障探针覆盖目标服务调用。
import static org.mockito.ArgumentMatchers.any;
// 引入 anyBoolean，为本场景提供断言或故障探针支持。
import static org.mockito.ArgumentMatchers.anyBoolean;
// 匹配任意长整型标识参数，用于仓储探针。
import static org.mockito.ArgumentMatchers.anyLong;
// 在真实方法边界插入撤权或故障逻辑，验证并发授权与回滚。
import static org.mockito.Mockito.doAnswer;
// 引入 doCallRealMethod，为本场景提供断言或故障探针支持。
import static org.mockito.Mockito.doCallRealMethod;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 按字段读取响应 JSON，避免把接口载荷转换成生产 DTO。
import com.fasterxml.jackson.databind.JsonNode;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 ByteArrayInputStream，为本场景提供所需的运行或测试能力。
import java.io.ByteArrayInputStream;
// 构造指向随机端口的本地 HTTP 地址。
import java.net.URI;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 明确以 UTF-8 编解码 JSON、SSE 或上传内容。
import java.nio.charset.StandardCharsets;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 记录 UTC 时间点和校验报告生成时间。
import java.time.Instant;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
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
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 提供隔离的真实 MySQL 数据库。
import org.testcontainers.containers.MySQLContainer;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=2", "spring.datasource.hikari.connection-timeout=500",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        "smart-mall.search.product-cleanup.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false", "smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.infrastructure.minio.access-key=synthetic", "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=",
        "smart-mall.embedding.api-key=", "spring.elasticsearch.uris=http://127.0.0.1:1",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试在审计读取取得业务结果后撤销权限，验证最终授权检查阻止返回数据，并覆盖匿名、错误角色和数据库故障。
class AuditLogFinalAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticAuditFence123!";
    // 固定本场景的业务接口路径，保证成功和拒绝请求命中同一操作。
    static final String BASE = "/admin/platform/audit-logs";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("audit_log_actor_final_authority_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(n -> false).withExposedPorts(6379);
    // 将测试容器地址和测试签名密钥注册到 Spring 配置，避免连接开发环境的依赖。
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        // 将数据源指向当前 MySQL 容器。
        r.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 绑定合成容器数据库账号。
        r.add("spring.datasource.username", MYSQL::getUsername);
        // 绑定合成容器数据库账号。
        r.add("spring.datasource.password", MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口。
        r.add("spring.data.redis.host", REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口。
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 使用测试 Redis 的认证配置。
        r.add("spring.data.redis.password", () -> "");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 encoder 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired PasswordEncoder encoder;
    // 注入 dataSource 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired javax.sql.DataSource dataSource;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean com.example.smartmall.admin.infrastructure.JdbcAuditLogRepository repository;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean com.example.smartmall.file.application.FileObjectStorageService files;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String, Object>> requests = new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String, Object> facts = new LinkedHashMap<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;

    // 在审计读取取得业务结果后撤销权限，验证最终授权检查阻止返回数据，并覆盖匿名、错误角色和数据库故障。
    @Test void currentPermissionAfterAuditReadWithholdsThePage() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seed();
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin = login("audit_admin"), customer = login("audit_customer"),
                // 通过真实登录取得指定参与者身份，后续持续复用该令牌检验授权变化。
                reviewer = login("audit_reviewer");
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        call("anonymous-list", null, "", 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        call("wrong-role-list", customer, "", 403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var page = data(call("admin-list", admin, "?actionCode=TEST_AUDIT_AUTH", 200));
        // 核对 JSON 中的业务明细，确认实际业务数据符合本场景的期望值。
        assertThat(page.path("items").size()).isEqualTo(2);
        // 撤销当前参与者的数据库授权，后续使用同一令牌检查即时拒绝。
        revoke();
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { call("warm-jwt-list-revoked", admin, "?actionCode=TEST_AUDIT_AUTH", 403); }
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        finally { restore(); }
        // 占满测试连接池的连接，构造旧 JWT 仍有效但当前数据库授权无法读取的场景。
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            call("warm-auth-db-unavailable", admin, "?actionCode=TEST_AUDIT_AUTH", 503);
        }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        call("sql-restored-list", admin, "?actionCode=TEST_AUDIT_AUTH", 200);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var once = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (once.compareAndSet(false, true)) {
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).find(any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { call("permission-revoked-after-audit-log-list", admin, "?actionCode=TEST_AUDIT_AUTH", 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).find(any()); }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        call("grant-restored-list", admin, "?actionCode=TEST_AUDIT_AUTH", 200);
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        call("invalid-result", admin, "?resultCode=UNKNOWN", 400);
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        call("anonymous-export-request", null, "/export-requests/996200", 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        call("wrong-role-export-request", customer, "/export-requests/996200", 403);
        // 调用/export-requests/996200 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var detail = data(call("admin-export-request", admin, "/export-requests/996200", 200));
        // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
        assertThat(detail.path("status").asText()).isEqualTo("PENDING");
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var exportOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (exportOnce.compareAndSet(false, true)) {
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).findExportRequest(anyLong());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { call("permission-revoked-after-audit-export-request", admin, "/export-requests/996200", 403); }
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        finally { restore(); }
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var missingOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (missingOnce.compareAndSet(false, true)) {
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).findExportRequest(anyLong());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { call("permission-revoked-after-missing-audit-export-request", admin, "/export-requests/996299", 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).findExportRequest(anyLong()); }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        call("grant-restored-export-request", admin, "/export-requests/996200", 200);
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        call("invalid-export-request-id", admin, "/export-requests/bad", 400);
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String exportBody = JSON.writeValueAsString(Map.of(
                "reason", "Quarterly security review evidence collection",
                "confirmationText", "EXPORT AUDIT LOGS"));
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        post("anonymous-export-post", null, "/export-requests", exportBody, 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        post("wrong-role-export-post", customer, "/export-requests", exportBody, 403);
        // 调用/export-requests 接口并保存结果供后续验证，预期 202（接受异步处理）。
        var created = data(post("admin-export-post", admin, "/export-requests", exportBody, 202));
        // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
        assertThat(created.path("status").asText()).isEqualTo("PENDING");
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var appendOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，让故障发生在真实业务操作已经到达的边界。
            inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (appendOnce.compareAndSet(false, true)) {
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 结束无返回值探针，不额外提供业务结果。
            return null;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).appendExportRequest(anyLong(), anyLong(), any(), any(), any(), any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { post("permission-revoked-after-audit-export-append", admin, "/export-requests", exportBody, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).appendExportRequest(anyLong(), anyLong(), any(), any(), any(), any()); }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 202（接受异步处理）。
        post("grant-restored-export-post", admin, "/export-requests", exportBody, 202);
        // 提交不合法输入，验证请求或业务校验。
        post("invalid-export-reason", admin, "/export-requests",
                JSON.writeValueAsString(Map.of("reason", "too short", "confirmationText", "EXPORT AUDIT LOGS")), 400);
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String decisionBody = JSON.writeValueAsString(Map.of(
                "approve", true, "reason", "Reviewed for incident investigation"));
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        patch("anonymous-export-decision", null, "/export-requests/996200/decision", decisionBody, 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        patch("wrong-role-export-decision", customer, "/export-requests/996200/decision", decisionBody, 403);
        // 调用/export-requests/996200/decision 接口并保存结果供后续验证。
        patch("self-approve-export-decision", admin, "/export-requests/996200/decision", decisionBody, 422);
        // 调用/export-requests/996200/decision 接口并保存结果供后续验证。
        var decided = data(patch("reviewer-export-decision", reviewer, "/export-requests/996200/decision",
                decisionBody, 200));
        // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
        assertThat(decided.path("status").asText()).isEqualTo("APPROVED");
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var decideOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (decideOnce.compareAndSet(false, true)) {
                // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
                CompletableFuture.runAsync(this::revokeExport).get(5, TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).decideExport(anyLong(), anyLong(), anyLong(), anyBoolean(), any(), any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效。
        try { patch("permission-revoked-after-audit-export-decision", reviewer,
                "/export-requests/996201/decision", decisionBody, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restoreExport(); doCallRealMethod().when(repository)
                .decideExport(anyLong(), anyLong(), anyLong(), anyBoolean(), any(), any()); }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        patch("grant-restored-export-decision", reviewer, "/export-requests/996201/decision", decisionBody, 200);
        // 提交不合法输入，验证请求或业务校验。
        patch("invalid-export-decision-reason", reviewer, "/export-requests/996201/decision",
                JSON.writeValueAsString(Map.of("approve", true, "reason", "no")), 400);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> new ByteArrayInputStream("id,trace_id\n".getBytes(StandardCharsets.UTF_8)))
                .when(files).get(any());
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        call("anonymous-export-download", null, "/export-requests/996210/download", 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        call("wrong-role-export-download", customer, "/export-requests/996210/download", 403);
        // 调用/export-requests/996210/download 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("reviewer-export-download", reviewer, "/export-requests/996210/download", 200);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var downloadOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (downloadOnce.compareAndSet(false, true)) {
                // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
                CompletableFuture.runAsync(this::revokeExport).get(5, TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).markDownloaded(anyLong(), anyLong(), any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效。
        try { call("permission-revoked-after-audit-export-download", reviewer,
                "/export-requests/996211/download", 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restoreExport(); doCallRealMethod().when(repository)
                .markDownloaded(anyLong(), anyLong(), any()); }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        call("grant-restored-export-download", reviewer, "/export-requests/996211/download", 200);
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        call("invalid-export-download-id", reviewer, "/export-requests/bad/download", 400);
        // 把合成夹具行数、seeded导出任务、模型预算尝试次数写入校验报告，供统一验收核对。
        facts.putAll(Map.of("seededRows", 2, "seededExportJobs", 2, "modelBudgetAttempts", 0,
                "readAfterRevocation", true, "exportReadAfterRevocation", true, "exportWriteAfterRevocation", true,
                "exportDecisionAfterRevocation", true, "seededReviewers", 1));
        // 把seededDownload任务写入校验报告，供统一验收核对。
        facts.put("seededDownloadJobs", 2);
        // 把导出Download变更后Revocation写入校验报告，供统一验收核对。
        facts.put("exportDownloadAfterRevocation", true);
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        completed = true;
    }

    // 写入当前场景需要的合成用户、授权和业务数据，为后续断言建立固定起点。
    void seed() {
        // 对合成测试密码生成真实编码摘要，使登录经过应用正常认证流程。
        String hash = encoder.encode(PASSWORD);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (999381,'audit_admin',?,'Synthetic audit','ACTIVE')", hash);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (999382,'audit_customer',?,'Synthetic audit','ACTIVE')", hash);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (999383,'audit_reviewer',?,'Synthetic audit','ACTIVE')", hash);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 999381,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 999382,id FROM sys_role WHERE role_code='CUSTOMER'");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 999383,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        // 插入合成审计记录，覆盖查询、脱敏、审批或导出场景。
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,created_at)
                VALUES (996100,'01AUDITLOG0000000000000001',999381,'PLATFORM_ADMIN','TEST_AUDIT_AUTH','USER','999381','SUCCESS','2026-10-20 12:00:00.000')
                """);
        // 插入合成审计记录，覆盖查询、脱敏、审批或导出场景。
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,created_at)
                VALUES (996101,'01AUDITLOG0000000000000002',999381,'PLATFORM_ADMIN','TEST_AUDIT_AUTH','USER','999382','SUCCESS','2026-10-20 13:00:00.000')
                """);
        // 插入运维维护任务夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO ops_maintenance_job(id,job_no,job_type,scope_json,status,progress_percent,requested_by,confirmation_hash)
                VALUES (996200,'AUD-EXP-996200','AUDIT_EXPORT','{}','PENDING',0,999381,UNHEX(REPEAT('aa',32)))
                """);
        // 插入运维维护任务夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO ops_maintenance_job(id,job_no,job_type,scope_json,status,progress_percent,requested_by,confirmation_hash)
                VALUES (996201,'AUD-EXP-996201','AUDIT_EXPORT','{}','PENDING',0,999381,UNHEX(REPEAT('aa',32)))
                """);
        // 插入私有文件元数据夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO sys_file_object(id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type,status,created_by)
                VALUES (996310,'audit-export-it','audit-export/996210.csv','export.csv','text/csv',12,UNHEX(REPEAT('ab',32)),'EXPORT','ACTIVE',999381)
                """);
        // 插入私有文件元数据夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO sys_file_object(id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type,status,created_by)
                VALUES (996311,'audit-export-it','audit-export/996211.csv','export.csv','text/csv',12,UNHEX(REPEAT('cd',32)),'EXPORT','ACTIVE',999381)
                """);
        // 插入运维维护任务夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO ops_maintenance_job(id,job_no,job_type,scope_json,status,progress_percent,requested_by,confirmation_hash,result_file_id,result_expires_at)
                VALUES (996210,'AUD-EXP-996210','AUDIT_EXPORT','{}','SUCCEEDED',100,999381,UNHEX(REPEAT('aa',32)),996310,DATE_ADD(CURRENT_TIMESTAMP(3), INTERVAL 1 DAY))
                """);
        // 插入运维维护任务夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO ops_maintenance_job(id,job_no,job_type,scope_json,status,progress_percent,requested_by,confirmation_hash,result_file_id,result_expires_at)
                VALUES (996211,'AUD-EXP-996211','AUDIT_EXPORT','{}','SUCCEEDED',100,999381,UNHEX(REPEAT('aa',32)),996311,DATE_ADD(CURRENT_TIMESTAMP(3), INTERVAL 1 DAY))
                """);
    }
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke() {
        // 撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        jdbc.update("DELETE FROM sys_user_role WHERE user_id IN (999381,999383)");
    }
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore() {
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 999381,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 999383,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
    }
    // 撤销审计导出相关授权，验证已有令牌不能绕过当前权限检查。
    void revokeExport() {
        // 撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='audit:export'");
    }
    // 恢复审计导出授权，供权限恢复后的路径使用。
    void restoreExport() {
        // 写入角色与权限关联，恢复或准备场景需要的数据库授权。
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='audit:export' WHERE r.role_code='PLATFORM_ADMIN'");
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。 参数依次提供登录账号。
    String login(String account) throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request = HttpRequest.newBuilder(uri("/auth/login")).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account", account, "password", PASSWORD))))
                .build();
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var result = http.send(request, HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        requests.add(Map.of("case", "login-" + account, "status", result.statusCode()));
        // 断言 HTTP 200，确认成功返回业务结果。
        assertThat(result.statusCode()).isEqualTo(200);
        // 从登录响应中提取访问令牌，供后续请求携带认证身份。
        return JSON.readTree(result.body()).path("data").path("accessToken").asText();
    }
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response) throws Exception { return JSON.readTree(response.body()).path("data"); }
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、访问令牌、预期状态码。
    HttpResponse<String> call(String name, String token, String query, int expected) throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder = HttpRequest.newBuilder(uri(BASE + query)).timeout(Duration.ofSeconds(20));
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var result = http.send(builder.GET().build(), HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        requests.add(Map.of("case", name, "status", result.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if (expected == 200 || expected == 202) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return result;
    }
    // 发送 POST 请求并检查响应，覆盖创建、提交或动作接口的授权路径。 参数依次提供场景名称、访问令牌、业务接口路径、请求或响应体、预期状态码。
    HttpResponse<String> post(String name, String token, String path, String body, int expected) throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder = HttpRequest.newBuilder(uri(BASE + path)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json");
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var result = http.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        requests.add(Map.of("case", name, "status", result.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if (expected == 200 || expected == 202) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return result;
    }
    // 发送 PATCH 请求验证部分更新或状态切换的结果。 参数依次提供场景名称、访问令牌、业务接口路径、请求或响应体、预期状态码。
    HttpResponse<String> patch(String name, String token, String path, String body, int expected) throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder = HttpRequest.newBuilder(uri(BASE + path)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json");
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var result = http.send(builder.method("PATCH", HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        requests.add(Map.of("case", name, "status", result.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if (expected == 200 || expected == 202) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return result;
    }
    // 把相对接口路径拼接到应用随机端口和 API 前缀，生成请求地址。 参数依次提供业务接口路径。
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    // 将请求轨迹、场景事实及完成标志写入 target/gates，供统一验收读取。
    @AfterEach void save() throws Exception {
        // 确定本场景的报告或夹具路径，将测试证据保存到指定位置。
        var output = Path.of("target/gates/audit-log-actor-final-authority-http.json");
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "Actual JWT/MySQL/Redis audit log list/export-request/decision/download; find/findExportRequest/appendExportRequest/decideExport/markDownloaded SQL then independent committed revocation withholds page/detail/write/decision/download."));
    }
}
