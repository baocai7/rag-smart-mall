package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 匹配 Mockito 调用参数，使故障探针覆盖目标服务调用。
import static org.mockito.ArgumentMatchers.any;
// 匹配任意整数参数，用于仓储故障探针。
import static org.mockito.ArgumentMatchers.anyInt;
// 匹配任意长整型标识参数，用于仓储探针。
import static org.mockito.ArgumentMatchers.anyLong;
// 允许匹配可为空的参数，使探针覆盖真实接口签名。
import static org.mockito.ArgumentMatchers.nullable;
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
// 本集成测试在常见问题列表读取取得业务结果后撤销权限，验证最终授权检查阻止返回数据，并覆盖匿名、错误角色和数据库故障。
class FaqListFinalAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticFaqListFence123!";
    // 固定本场景的业务接口路径，保证成功和拒绝请求命中同一操作。
    static final String BASE = "/admin/cs/faqs";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("faq_list_actor_final_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean com.example.smartmall.faq.infrastructure.JdbcFaqRepository repository;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String, Object>> requests = new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String, Object> facts = new LinkedHashMap<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;

    // 在常见问题列表读取取得业务结果后撤销权限，验证最终授权检查阻止返回数据，并覆盖匿名、错误角色和数据库故障。
    @Test void currentPermissionAfterFaqListReadWithholdsThePage() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seed();
        // 通过真实登录取得顾客身份，后续持续复用该令牌检验授权变化。
        String agent = login("faq_list_agent"), customer = login("faq_list_customer");
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        call("anonymous-list", null, "", 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        call("wrong-role-list", customer, "", 403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var page = data(call("agent-list", agent, "", 200));
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        assertThat(page.path("total").asInt()).isEqualTo(1);
        // 核对 JSON 中的业务明细，确认实际业务数据符合本场景的期望值。
        assertThat(page.path("items").size()).isEqualTo(1);
        // 撤销当前参与者的数据库授权，后续使用同一令牌检查即时拒绝。
        revoke();
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { call("warm-jwt-list-revoked", agent, "", 403); }
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        finally { restore(); }
        // 占满测试连接池的连接，构造旧 JWT 仍有效但当前数据库授权无法读取的场景。
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            call("warm-auth-db-unavailable", agent, "", 503);
        }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        call("sql-restored-list", agent, "", 200);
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
        }).when(repository).findPage(any(), any(), anyInt(), anyInt());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { call("permission-revoked-after-faq-list", agent, "", 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).findPage(any(), any(), anyInt(), anyInt()); }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        call("grant-restored-list", agent, "", 200);
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        call("invalid-status", agent, "?status=DELETED", 400);
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        call("anonymous-detail", null, "/998100", 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        call("wrong-role-detail", customer, "/998100", 403);
        // 调用/998100 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var detail = data(call("agent-detail", agent, "/998100", 200));
        // 核对 JSON 中的FAQ 标识 / 业务标识，确认实际业务数据符合本场景的期望值。
        assertThat(detail.path("faq").path("id").asText()).isEqualTo("998100");
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        call("missing-detail", agent, "/998199", 404);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var detailOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (detailOnce.compareAndSet(false, true)) {
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).findDetail(anyLong());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { call("permission-revoked-after-faq-detail", agent, "/998100", 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).findDetail(anyLong()); }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        call("grant-restored-detail", agent, "/998100", 200);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var missingOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 先执行仓储或服务的真实实现，让故障发生在真实业务操作已经到达的边界。
                return inv.callRealMethod();
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            } finally {
                // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
                if (missingOnce.compareAndSet(false, true)) {
                    // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).findDetail(anyLong());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { call("permission-revoked-after-missing-faq-detail", agent, "/998199", 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).findDetail(anyLong()); }
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        call("invalid-faq-id", agent, "/0", 400);
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String createBody = JSON.writeValueAsString(Map.of(
                "title", "Synthetic create kept",
                "question", "How do I create a FAQ?",
                "answer", "Use the FAQ create endpoint."));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String withheldBody = JSON.writeValueAsString(Map.of(
                "title", "Synthetic create withheld",
                "question", "Should a revoked write keep the FAQ?",
                "answer", "No, the create must roll back."));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String restoredBody = JSON.writeValueAsString(Map.of(
                "title", "Synthetic create restored",
                "question", "Can create succeed after grant restore?",
                "answer", "Yes, the create is allowed again."));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String missingProductBody = JSON.writeValueAsString(Map.of(
                "productId", "998199",
                "title", "Synthetic missing product",
                "question", "What if the product is missing?",
                "answer", "Return not found after current permission."));
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        post("anonymous-create", null, "", createBody, 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        post("wrong-role-create", customer, "", createBody, 403);
        // 调用场景业务接口并保存结果供后续验证，预期 201（成功创建记录）。
        var created = data(post("agent-create", agent, "", createBody, 201));
        // 核对 JSON 中的FAQ 标识 / title，确认实际业务数据符合本场景的期望值。
        assertThat(created.path("faq").path("title").asText()).isEqualTo("Synthetic create kept");
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var createOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (createOnce.compareAndSet(false, true)) {
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { post("permission-revoked-after-faq-create", agent, "", withheldBody, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).create(anyLong(), any(), nullable(Long.class),
                any(), anyLong(), any(), any(), nullable(LocalDateTime.class), nullable(LocalDateTime.class),
                anyLong(), any(), any(), any()); }
        // 断言数据库事实：统计FAQ 主记录的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_faq WHERE title=?", Integer.class,
                "Synthetic create withheld")).isZero();
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 201（成功创建记录）。
        var restored = data(post("grant-restored-create", agent, "", restoredBody, 201));
        // 核对 JSON 中的FAQ 标识 / title，确认实际业务数据符合本场景的期望值。
        assertThat(restored.path("faq").path("title").asText()).isEqualTo("Synthetic create restored");
        // 提交不合法输入，验证请求或业务校验。
        post("invalid-create-title", agent, "", JSON.writeValueAsString(Map.of(
                "title", " ", "question", "How?", "answer", "No.")), 400);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var missingProductOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 先执行仓储或服务的真实实现，让故障发生在真实业务操作已经到达的边界。
                return inv.callRealMethod();
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            } finally {
                // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
                if (missingProductOnce.compareAndSet(false, true)) {
                    // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).productExists(anyLong());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { post("permission-revoked-after-missing-create-product", agent, "", missingProductBody, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).productExists(anyLong()); }
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        post("missing-create-product", agent, "", missingProductBody, 404);
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String draftBody = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 0,
                "question", "Synthetic draft kept",
                "answer", "Keep this draft version."));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String withheldDraft = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 1,
                "question", "Synthetic draft withheld",
                "answer", "This draft must roll back."));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String restoredDraft = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 1,
                "question", "Synthetic draft restored",
                "answer", "Draft is allowed again."));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String missingDraft = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 0,
                "question", "Synthetic missing FAQ draft",
                "answer", "Return not found after current permission."));
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        post("anonymous-draft", null, "/998100/versions", draftBody, 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        post("wrong-role-draft", customer, "/998100/versions", draftBody, 403);
        // 调用/998100/versions 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var drafted = data(post("agent-draft", agent, "/998100/versions", draftBody, 200));
        // 核对 JSON 中的FAQ 标识 / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(drafted.path("faq").path("version").asInt()).isEqualTo(1);
        // 调用场景业务接口并保存结果供后续验证。
        String keptDraftId = drafted.path("versions").get(0).path("id").asText();
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var draftOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (draftOnce.compareAndSet(false, true)) {
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { post("permission-revoked-after-faq-draft", agent, "/998100/versions", withheldDraft, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).createDraftVersion(anyLong(), anyInt(),
                anyLong(), any(), any(), nullable(LocalDateTime.class), nullable(LocalDateTime.class),
                anyLong(), any(), any(), any()); }
        // 断言数据库事实：统计FAQ 版本的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_faq_version WHERE question=?", Integer.class,
                "Synthetic draft withheld")).isZero();
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        var restoredDrafted = data(post("grant-restored-draft", agent, "/998100/versions", restoredDraft, 200));
        // 核对 JSON 中的FAQ 标识 / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(restoredDrafted.path("faq").path("version").asInt()).isEqualTo(2);
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        post("invalid-draft-faq-id", agent, "/0/versions", draftBody, 400);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var missingDraftOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 先执行仓储或服务的真实实现，让故障发生在真实业务操作已经到达的边界。
                return inv.callRealMethod();
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            } finally {
                // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
                if (missingDraftOnce.compareAndSet(false, true)) {
                    // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { post("permission-revoked-after-missing-faq-draft", agent, "/998199/versions", missingDraft, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).createDraftVersion(anyLong(), anyInt(),
                anyLong(), any(), any(), nullable(LocalDateTime.class), nullable(LocalDateTime.class),
                anyLong(), any(), any(), any()); }
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        post("missing-faq-draft", agent, "/998199/versions", missingDraft, 404);
        // 保存更新路径，供后续步骤读取、传递或核对本次业务结果。
        String updatePath = "/998100/versions/" + keptDraftId;
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String updateBody = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 2,
                "question", "Synthetic update kept",
                "answer", "Keep this draft update."));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String withheldUpdate = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 3,
                "question", "Synthetic update withheld",
                "answer", "This draft update must roll back."));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String restoredUpdate = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 3,
                "question", "Synthetic update restored",
                "answer", "Draft update is allowed again."));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String missingUpdate = JSON.writeValueAsString(Map.of(
                "expectedFaqVersion", 0,
                "question", "Synthetic missing FAQ update",
                "answer", "Return not found after current permission."));
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        put("anonymous-update-draft", null, updatePath, updateBody, 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        put("wrong-role-update-draft", customer, updatePath, updateBody, 403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var updated = data(put("agent-update-draft", agent, updatePath, updateBody, 200));
        // 核对 JSON 中的FAQ 标识 / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(updated.path("faq").path("version").asInt()).isEqualTo(3);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var updateOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (updateOnce.compareAndSet(false, true)) {
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { put("permission-revoked-after-faq-update-draft", agent, updatePath, withheldUpdate, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).updateDraft(anyLong(), anyLong(), anyInt(),
                any(), any(), nullable(LocalDateTime.class), nullable(LocalDateTime.class),
                anyLong(), any(), any(), any()); }
        // 断言数据库事实：统计FAQ 版本的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_faq_version WHERE question=?", Integer.class,
                "Synthetic update withheld")).isZero();
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        var restoredUpdated = data(put("grant-restored-update-draft", agent, updatePath, restoredUpdate, 200));
        // 核对 JSON 中的FAQ 标识 / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(restoredUpdated.path("faq").path("version").asInt()).isEqualTo(4);
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        put("invalid-update-draft-id", agent, "/0/versions/1", updateBody, 400);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var missingUpdateOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 先执行仓储或服务的真实实现，让故障发生在真实业务操作已经到达的边界。
                return inv.callRealMethod();
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            } finally {
                // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
                if (missingUpdateOnce.compareAndSet(false, true)) {
                    // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效。
        try { put("permission-revoked-after-missing-faq-update-draft", agent,
                "/998199/versions/998199", missingUpdate, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).updateDraft(anyLong(), anyLong(), anyInt(),
                any(), any(), nullable(LocalDateTime.class), nullable(LocalDateTime.class),
                anyLong(), any(), any(), any()); }
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        put("missing-faq-update-draft", agent, "/998199/versions/998199", missingUpdate, 404);
        // 查询FAQ 版本的实际数据，供接口结果或业务状态断言使用。
        Long otherDraftId = jdbc.queryForObject(
                "SELECT id FROM ai_faq_version WHERE faq_id=998100 AND id<>? AND status='DRAFT'",
                Long.class, Long.parseUnsignedLong(keptDraftId));
        // 保存提交审核结果路径，供后续步骤读取、传递或核对本次业务结果。
        String submitPath = "/998100/versions/" + otherDraftId + "/submit";
        // 保存keptSubmit路径，供后续步骤读取、传递或核对本次业务结果。
        String keptSubmitPath = "/998100/versions/" + keptDraftId + "/submit";
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String submitBody = JSON.writeValueAsString(Map.of("expectedFaqVersion", 4));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String withheldSubmit = JSON.writeValueAsString(Map.of("expectedFaqVersion", 5));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String restoredSubmit = JSON.writeValueAsString(Map.of("expectedFaqVersion", 5));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String missingSubmit = JSON.writeValueAsString(Map.of("expectedFaqVersion", 0));
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        post("anonymous-submit", null, submitPath, submitBody, 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        post("wrong-role-submit", customer, submitPath, submitBody, 403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var submitted = data(post("agent-submit", agent, submitPath, submitBody, 200));
        // 核对 JSON 中的FAQ 标识 / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(submitted.path("faq").path("version").asInt()).isEqualTo(5);
        // 核对 JSON 中的versions，确认实际业务数据符合本场景的期望值。
        assertThat(submitted.path("versions").findValuesAsText("status")).contains("PENDING_REVIEW");
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var submitOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (submitOnce.compareAndSet(false, true)) {
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { post("permission-revoked-after-faq-submit", agent, keptSubmitPath, withheldSubmit, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository)
                .submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()); }
        // 断言数据库事实：读取FAQ 版本的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_faq_version WHERE id=?", String.class,
                Long.parseUnsignedLong(keptDraftId))).isEqualTo("DRAFT");
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        var restoredSubmitted = data(post("grant-restored-submit", agent, keptSubmitPath, restoredSubmit, 200));
        // 核对 JSON 中的FAQ 标识 / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(restoredSubmitted.path("faq").path("version").asInt()).isEqualTo(6);
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        post("invalid-submit-id", agent, "/0/versions/1/submit", submitBody, 400);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var missingSubmitOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 先执行仓储或服务的真实实现，让故障发生在真实业务操作已经到达的边界。
                return inv.callRealMethod();
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            } finally {
                // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
                if (missingSubmitOnce.compareAndSet(false, true)) {
                    // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效。
        try { post("permission-revoked-after-missing-faq-submit", agent,
                "/998199/versions/998199/submit", missingSubmit, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository)
                .submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()); }
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        post("missing-faq-submit", agent, "/998199/versions/998199/submit", missingSubmit, 404);
        // 通过真实登录取得指定参与者身份，后续持续复用该令牌检验授权变化。
        String reviewer = login("faq_list_reviewer");
        // 保存审核通过结果路径，供后续步骤读取、传递或核对本次业务结果。
        String approvePath = "/998100/versions/" + otherDraftId + "/approve";
        // 保存keptApprove路径，供后续步骤读取、传递或核对本次业务结果。
        String keptApprovePath = "/998100/versions/" + keptDraftId + "/approve";
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String approveBody = JSON.writeValueAsString(Map.of("expectedFaqVersion", 6));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String withheldApprove = JSON.writeValueAsString(Map.of("expectedFaqVersion", 7));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String restoredApprove = JSON.writeValueAsString(Map.of("expectedFaqVersion", 7));
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String missingApprove = JSON.writeValueAsString(Map.of("expectedFaqVersion", 0));
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        post("anonymous-approve", null, approvePath, approveBody, 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        post("wrong-role-approve", customer, approvePath, approveBody, 403);
        // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        post("self-approve", agent, approvePath, approveBody, 409);
        // 调用场景业务接口并保存结果供后续验证，预期 202（接受异步处理）。
        var approved = data(post("reviewer-approve", reviewer, approvePath, approveBody, 202));
        // 核对 JSON 中的FAQ 标识 / FAQ 标识 / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(approved.path("faq").path("faq").path("version").asInt()).isEqualTo(7);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var approveOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (approveOnce.compareAndSet(false, true)) {
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { post("permission-revoked-after-faq-approve", reviewer, keptApprovePath, withheldApprove, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).approveAndEnqueue(anyLong(), anyLong(),
                anyInt(), anyLong(), anyLong(), anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any()); }
        // 断言数据库事实：统计FAQ 版本的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_faq_version WHERE id=? AND approved_by IS NULL",
                Integer.class, Long.parseUnsignedLong(keptDraftId))).isEqualTo(1);
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 202（接受异步处理）。
        var restoredApproved = data(post("grant-restored-approve", reviewer, keptApprovePath, restoredApprove, 202));
        // 核对 JSON 中的FAQ 标识 / FAQ 标识 / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(restoredApproved.path("faq").path("faq").path("version").asInt()).isEqualTo(8);
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        post("invalid-approve-id", reviewer, "/0/versions/1/approve", approveBody, 400);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var missingApproveOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 先执行仓储或服务的真实实现，让故障发生在真实业务操作已经到达的边界。
                return inv.callRealMethod();
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            } finally {
                // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
                if (missingApproveOnce.compareAndSet(false, true)) {
                    // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).findDetail(anyLong());
        // 复用撤权前取得的令牌调用，确认当前权限检查生效。
        try { post("permission-revoked-after-missing-faq-approve", reviewer,
                "/998199/versions/998199/approve", missingApprove, 403); }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        finally { restore(); doCallRealMethod().when(repository).findDetail(anyLong()); }
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        post("missing-faq-approve", reviewer, "/998199/versions/998199/approve", missingApprove, 404);
        // 把合成夹具行数、模型预算尝试次数、读取变更后Revocation写入校验报告，供统一验收核对。
        facts.putAll(Map.of("seededRows", 1, "modelBudgetAttempts", 0, "readAfterRevocation", true,
                "detailReadAfterRevocation", true, "createWriteAfterRevocation", true,
                "createdRows", 2, "draftWriteAfterRevocation", true, "draftRows", 2,
                "updateDraftWriteAfterRevocation", true, "updateDraftRows", 2));
        // 把提交审核结果写入变更后Revocation写入校验报告，供统一验收核对。
        facts.put("submitWriteAfterRevocation", true);
        // 把submitted记录行数写入校验报告，供统一验收核对。
        facts.put("submittedRows", 2);
        // 把审核通过结果写入变更后Revocation写入校验报告，供统一验收核对。
        facts.put("approveWriteAfterRevocation", true);
        // 把approved记录行数写入校验报告，供统一验收核对。
        facts.put("approvedRows", 2);
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        completed = true;
    }

    // 写入当前场景需要的合成用户、授权和业务数据，为后续断言建立固定起点。
    void seed() {
        // 对合成测试密码生成真实编码摘要，使登录经过应用正常认证流程。
        String hash = encoder.encode(PASSWORD);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (999391,'faq_list_agent',?,'Synthetic faq','ACTIVE')", hash);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (999392,'faq_list_customer',?,'Synthetic faq','ACTIVE')", hash);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (999393,'faq_list_reviewer',?,'Synthetic faq','ACTIVE')", hash);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 999391,id FROM sys_role WHERE role_code='CUSTOMER_SERVICE'");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 999392,id FROM sys_role WHERE role_code='CUSTOMER'");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 999393,id FROM sys_role WHERE role_code='CUSTOMER_SERVICE'");
        // 插入FAQ 主记录夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("""
                INSERT INTO ai_faq(id,faq_code,title,status,created_by,version)
                VALUES (998100,'FAQ-LIST-IT','Synthetic FAQ list','ENABLED',999391,0)
                """);
    }
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke() {
        // 撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        jdbc.update("DELETE FROM sys_user_role WHERE user_id IN (999391,999393)");
    }
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore() {
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 999391,id FROM sys_role WHERE role_code='CUSTOMER_SERVICE'");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 999393,id FROM sys_role WHERE role_code='CUSTOMER_SERVICE'");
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
        if (expected == 200) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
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
        if (expected == 200 || expected == 201 || expected == 202) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return result;
    }
    // 发送 PUT 请求验证完整替换操作的响应。 参数依次提供场景名称、访问令牌、业务接口路径、请求或响应体、预期状态码。
    HttpResponse<String> put(String name, String token, String path, String body, int expected) throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder = HttpRequest.newBuilder(uri(BASE + path)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json");
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var result = http.send(builder.PUT(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        requests.add(Map.of("case", name, "status", result.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if (expected == 200) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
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
        var output = Path.of("target/gates/faq-list-actor-final-authority-http.json");
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "Actual JWT/MySQL/Redis FAQ list/detail/create/draft/update/submit/approve; findPage/findDetail/create/createDraftVersion/updateDraft/submit/approveAndEnqueue SQL then independent committed revocation withholds page/detail/write."));
    }
}
