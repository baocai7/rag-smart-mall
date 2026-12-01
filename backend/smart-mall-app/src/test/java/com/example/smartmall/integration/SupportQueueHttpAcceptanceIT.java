// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.doAnswer;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.doCallRealMethod;

// 引入 com.example.smartmall.auth.domain.RbacCache，用于本场景的依赖装配。
import com.example.smartmall.auth.domain.RbacCache;
// 引入 com.example.smartmall.support.domain.SupportConversationPage，用于本场景的依赖装配。
import com.example.smartmall.support.domain.SupportConversationPage;
// 引入文件及基础设施端口相关类型，供当前集成场景装配与验证。
import com.example.smartmall.support.infrastructure.JdbcSupportConversationRepository;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 com.zaxxer.hikari.HikariDataSource，用于本场景的依赖装配。
import com.zaxxer.hikari.HikariDataSource;
// 引入 Java 接口与签名地址构造工具。
import java.net.URI;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.*;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Instant;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.CompletableFuture;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.TimeUnit;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 随机端口读取支持。
import org.springframework.boot.test.web.server.LocalServerPort;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 认证与权限支持。
import org.springframework.security.crypto.password.PasswordEncoder;
// 引入 Spring 测试上下文生命周期隔离支持。
import org.springframework.test.annotation.DirtiesContext;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入 Spring 真实 Bean 的故障注入支持。
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.support.TransactionSynchronizationManager;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 执行该测试需启动隔离 MySQL/Redis 并写入合成夹具；镜像不拉取，仓储监视器执行真实查询，仅协调独立提交的权限变化。
/**
 * Execution requires approved isolated MySQL/Redis startup, synthetic fixture writes
 * and Testcontainers cleanup. Images cannot be pulled. The repository spy delegates
 * the real queue query and only coordinates a separately committed authority change.
 */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // 关闭测试启动横幅；限制测试日志级别。
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        // 固定连接池大小，便于精确构造数据库连接耗尽。
        "spring.datasource.hikari.maximum-pool-size=2", "spring.datasource.hikari.minimum-idle=1",
        // 限制等待数据库连接的时间。
        "spring.datasource.hikari.connection-timeout=500",
        // 关闭RAG 恢复任务；关闭知识索引工作线程。
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        // 关闭商品增量工作线程；关闭订单超时任务。
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        // 关闭商品索引清理；关闭商品索引重建。
        "smart-mall.search.product-cleanup.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        // 关闭审计导出任务；关闭对象存储集成。
        "smart-mall.admin.audit-export.enabled=false", "smart-mall.infrastructure.minio.enabled=false",
        // 为测试对象存储提供合成认证值。
        "smart-mall.infrastructure.minio.access-key=synthetic", "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        // 指定本地测试上游或空地址；配置合成上游标识或空值。
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        // 指定本地测试上游或空地址；配置合成上游标识或空值。
        "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=",
        // 设置测试 Elasticsearch 地址；关闭spring.data.redis.ssl.enabled。
        "spring.elasticsearch.uris=http://127.0.0.1:1", "spring.data.redis.ssl.enabled=false",
        // 固定 smart-mall.security.rbac.cache-ttl 的测试值为 10m。
        "smart-mall.security.rbac.cache-ttl=10m",
        // 限定测试浏览器来源以验证 CORS。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 配置合成的个人信息加密密钥。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 关闭ES 健康检查；关闭Redis 仓储扫描。
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证客服工作队列与隐私过滤的集成行为。
class SupportQueueHttpAcceptanceIT {
    // 保存 被测 HTTP 资源路径，供本类场景共享。
    static final String PATH = "/api/v1/admin/cs/conversations";
    // 保存 测试登录口令，供本类场景共享。
    static final String PASSWORD = "SyntheticQueue123!";
    // 保存 CUSTOM_USER、CUSTOM_ROLE，供本类场景共享。
    static final long CUSTOM_USER = 959001, CUSTOM_ROLE = 959101;
    // 保存 CUSTOM_ROLE_CODE，供本类场景共享。
    static final String CUSTOM_ROLE_CODE = "SYNTHETIC_SUPPORT_READER";
    // 保存 REVOKED_PERMISSION，供本类场景共享。
    static final String REVOKED_PERMISSION = "synthetic:support:959001-revoked";
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON = new ObjectMapper();
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 只使用本地已有镜像。
            .withImagePullPolicy(name -> false)
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("support_queue_http_it").withUsername("test").withPassword("synthetic-test");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            // 只使用本地已有镜像；将容器服务端口映射到宿主随机端口。
            .withImagePullPolicy(name -> false).withExposedPorts(6379);
    // 将下面的方法作为容器连接参数的动态配置来源。
    @DynamicPropertySource
    // 注册测试依赖的动态地址及合成安全配置。
    // 参数 r：动态配置注册器或当前响应。
    static void properties(DynamicPropertyRegistry r) {
        // 使用测试 MySQL 容器的 JDBC 地址；使用测试数据库用户名。
        // 使用测试 MySQL 容器的 JDBC 地址。
        // 使用测试数据库用户名。
        r.add("spring.datasource.url", MYSQL::getJdbcUrl); r.add("spring.datasource.username", MYSQL::getUsername);
        // 使用容器合成数据库口令；使用 Redis 容器实际宿主地址。
        // 使用容器合成数据库口令。
        // 使用 Redis 容器实际宿主地址。
        r.add("spring.datasource.password", MYSQL::getPassword); r.add("spring.data.redis.host", REDIS::getHost);
        // 使用 Redis 映射到宿主机的端口；配置测试 Redis 认证参数。
        // 使用 Redis 映射到宿主机的端口。
        // 配置测试 Redis 认证参数。
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379)); r.add("spring.data.redis.password", () -> "");
        // 使用测试专用 JWT 私钥进行签名。
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 使用测试专用 JWT 公钥验证令牌。
        r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }
    // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
    @LocalServerPort int port;
    // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
    @Autowired JdbcTemplate jdbc;
    // 从测试上下文注入测试用户密码编码器。
    @Autowired PasswordEncoder passwords;
    // 从测试上下文注入并发任务线程池。
    @Autowired HikariDataSource pool;
    // 从测试上下文注入读取当前数据库角色权限的查询端口。
    @Autowired RbacCache rbac;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @MockitoSpyBean JdbcSupportConversationRepository conversations;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建可追加的场景结果集合。
    final List<Map<String,Object>> observations = new ArrayList<>();
    // 创建保留插入顺序的验收事实映射。
    final Map<String,Object> facts = Collections.synchronizedMap(new LinkedHashMap<>());
    // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
    boolean completed;

    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(90)
    // 验证客服队列使用最新可见事实、保护隐私，并在数据库不可用时拒绝返回结果。
    void queueUsesLatestVisibleFactsProtectsPrivacyAndFailsClosedOnDatabaseOutage() throws Exception {
        // 记录plannedHttpObservations，供最终验收证据核对。
        facts.put("plannedHttpObservations", 44);
        // 写入本场景需要的合成业务数据与权限夹具。
        fixtures();
        // 记录syntheticFixturesReady，供最终验收证据核对。
        facts.put("syntheticFixturesReady", true);
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String cs = login(0), admin = login(1), customer = login(2), operator = login(3);
        // 场景 anonymous-denied：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        call("anonymous-denied", PATH, null, 401);
        // 场景 customer-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("customer-denied", PATH, customer, 403);
        // 场景 operator-without-queue-permission-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("operator-without-queue-permission-denied", PATH, operator, 403);
        // 场景 customer-service-queue：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var all = call("customer-service-queue", PATH, cs, 200);
        // 要求成功响应带 no-store，避免浏览器缓存权限相关业务数据。
        assertThat(all.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言 all的响应内容不泄露或不包含 "synthetic-private", "13800138000", "guest_key", "userId", "content", "title", "comment"。
        assertThat(all.body()).doesNotContain("synthetic-private", "13800138000", "guest_key", "userId", "content", "title", "comment");
        // 解析统一响应包并返回 data 业务节点。
        var page = data(all);
        // 断言 分页返回结果中的 总条数等于 5。
        assertThat(page.path("total").asInt()).isEqualTo(5);
        // 断言 data(call("platform-admin-queue", PATH, admin, 200))中的 总条数等于 5。
        assertThat(data(call("platform-admin-queue", PATH, admin, 200)).path("total").asInt()).isEqualTo(5);
        // 场景 first-page：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var first = data(call("first-page", PATH + "?size=2", cs, 200));
        // 场景 second-page：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var second = data(call("second-page", PATH + "?size=2&page=2", cs, 200));
        // 断言 first中的 结果列表、sessionNo等于 no(922108)。
        assertThat(first.path("items").get(0).path("sessionNo").asText()).isEqualTo(no(922108));
        // 建立去重集合，核对消息序号或事件标识的唯一性。
        Set<String> seen = new HashSet<>();
        // 断言 seen.add(item中的 sessionNo为真。
        first.path("items").forEach(item -> assertThat(seen.add(item.path("sessionNo").asText())).isTrue());
        // 断言 seen.add(item中的 sessionNo为真。
        second.path("items").forEach(item -> assertThat(seen.add(item.path("sessionNo").asText())).isTrue());
        // 场景 knowledge-positive：发送该步骤的真实业务请求并保留响应供后续核对。
        total("knowledge-positive", "?intent=KNOWLEDGE&satisfaction=POSITIVE&knowledgeHit=true&toolFailed=false", cs, 1);
        // 场景 tool-failure：发送该步骤的真实业务请求并保留响应供后续核对。
        total("tool-failure", "?toolFailed=true&satisfaction=NEGATIVE&status=CLOSED", cs, 1);
        // 场景 known-no-hit：发送该步骤的真实业务请求并保留响应供后续核对。
        total("known-no-hit", "?knowledgeHit=false", cs, 1);
        // 场景 unknown-not-false：发送该步骤的真实业务请求并保留响应供后续核对。
        total("unknown-not-false", "?toolFailed=false", cs, 1);
        // 场景 latest-attempt-not-old-feedback：发送该步骤的真实业务请求并保留响应供后续核对。
        total("latest-attempt-not-old-feedback", "?intent=UNKNOWN&satisfaction=UNRATED", cs, 3);
        // 更新ai_mcp_call 表的 status='ERROR',result_code='SYNTHETIC_ERROR'，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ai_mcp_call SET status='ERROR',result_code='SYNTHETIC_ERROR' WHERE id=922501");
        // 场景 tool-audit-failure-without-trace-error-code：发送该步骤的真实业务请求并保留响应供后续核对。
        total("tool-audit-failure-without-trace-error-code", "?toolFailed=true", cs, 2);
        // 场景 unknown-or-failed-never-counted-as-tool-success：发送该步骤的真实业务请求并保留响应供后续核对。
        total("unknown-or-failed-never-counted-as-tool-success", "?toolFailed=false", cs, 0);
        // 场景 time-range-empty：发送该步骤的真实业务请求并保留响应供后续核对。
        total("time-range-empty", "?from=2026-10-21T00:00:00", cs, 0);
        // 场景 out-of-range-page：发送该步骤的真实业务请求并保留响应供后续核对。
        total("out-of-range-page", "?page=10000", cs, 5);
        // 逐个处理 List.of("?page=0", "?size=101", "?intent=INVALID", "?satisfaction=NONE", "?knowledgeHit=0",，验证每条记录或等待每个并发结果。
        for (String query : List.of("?page=0", "?size=101", "?intent=INVALID", "?satisfaction=NONE", "?knowledgeHit=0",
                // 补充当前合成请求、断言或证据的文本参数。
                "?toolFailed=maybe", "?from=invalid", "?from=2026-10-22T00:00:00&to=2026-10-21T00:00:00")) {
            // 场景 invalid-query：核对非法路径、查询或请求体的输入边界，预期 400（参数或格式校验失败）。
            call("invalid-query", PATH + query, cs, 400);
        }
        // 记录baselineBeforePoolHttpObservations，供最终验收证据核对。
        facts.put("baselineBeforePoolHttpObservations", observations.size());
        // 复用已有令牌，逐一验证权限或账户状态改变后的客服队列访问。
        currentAuthorityScenarios(cs);
        // 在真实队列查询返回后，通过独立提交撤权检验最终权限复查。
        independentCommittedRevocation(cs);
        // 上面先预热角色权限缓存，再使业务查询自身获取连接失败，单独验证业务数据库故障。
        // Warm RBAC cache above, then fail this business query's own connection acquisition.
        // 先访问认证路径预热权限状态，确保后续用例覆盖已有缓存或 JWT。
        warm(922001, "CUSTOMER_SERVICE");
        // 在独立数据库连接范围内执行操作，结束时自动释放连接。
        try (var a = pool.getConnection(); var b = pool.getConnection()) {
            // 场景 queue-database-pool-unavailable：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
            var failed = call("queue-database-pool-unavailable", PATH, cs, 503);
            // 断言 failed.headers().firstValue("Retry-After")包含 "1"。
            assertThat(failed.headers().firstValue("Retry-After")).contains("1");
            // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
            assertThat(failed.body()).doesNotContain("jdbc:", "synthetic-test", "Hikari");
        }
        // 场景 database-recovered：发送该步骤的真实业务请求并保留响应供后续核对。
        total("database-recovered", "", cs, 5);
        // 断言 cs_ticket 表记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cs_ticket", Integer.class)).isZero();
        // 断言 聊天会话记录数等于 8。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_session", Integer.class)).isEqualTo(8);
        // 记录visibleSessions，供最终验收证据核对。
        facts.put("visibleSessions", 5);
        // 记录storedSessions，供最终验收证据核对。
        facts.put("storedSessions", 8);
        // 记录ticketRows，供最终验收证据核对。
        facts.put("ticketRows", 0);
        // 记录baselineHttpObservations，供最终验收证据核对。
        facts.put("baselineHttpObservations", 30);
        // 记录authorityHttpObservations，供最终验收证据核对。
        facts.put("authorityHttpObservations", 14);
        // 断言 HTTP 场景观测记录的数量为 44。
        assertThat(observations).hasSize(44);
        // 仅在前面的业务断言全部通过后，将场景标记为完成。
        completed = true;
    }

    // 在每个用例结束后归档证据或释放测试资源。
    @AfterEach
    // 即使用例中途失败，也归档已收集的 HTTP 请求证据。
    void archiveRequestsEvenWhenAnAssertionFails() throws Exception {
        // 确定当前场景的验收证据或合成资源文件路径。
        Path output = Path.of(System.getProperty("smartmall.gate.support-output", "target/gates/support-queue-http.json"));
        // 创建本次验收证据的父目录，供结果写出。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        try (var stream = Files.newOutputStream(output, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            // 将请求与业务事实以可读 JSON 归档到测试输出目录。
            JSON.writerWithDefaultPrettyPrinter().writeValue(stream, Map.of("generatedAt", Instant.now().toString(),
                    // 设置用例完成标记、httpObservationCount、HTTP 请求记录、业务事实等结构化参数或证据字段。
                    "completed", completed, "httpObservationCount", observations.size(), "requests", observations, "facts", facts,
                    // 设置验证范围等结构化参数或证据字段。
                    "scope", "Real local login/HTTP/JWT, warm Redis RBAC and current MySQL authority; real queue queries with a delegating timing spy",
                    // 设置验证边界等结构化参数或证据字段。
                    "limitations", "Synthetic isolated identities and conversation facts; one committed revocation after the actual query and pool exhaustion; no formal provider, UI, capacity, multi-instance or system acceptance"));
        }
    }

    // 复用已有令牌，逐一验证权限或账户状态改变后的客服队列访问。
    // 参数 cs：本场景传入的 String 类型参数。
    void currentAuthorityScenarios(String cs) throws Exception {
        // 先访问认证路径预热权限状态，确保后续用例覆盖已有缓存或 JWT。
        warm(922001, "CUSTOMER_SERVICE");
        // 断言 用户账户数据库记录等于 1。
        assertThat(jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=922001")).isEqualTo(1);
        // 场景 warm-jwt-current-user-disabled：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { call("warm-jwt-current-user-disabled", PATH, cs, 403); }
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        finally { jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=922001"); }
        // 场景 current-user-restored：发送该步骤的真实业务请求并保留响应供后续核对。
        total("current-user-restored", "", cs, 5);

        // 先访问认证路径预热权限状态，确保后续用例覆盖已有缓存或 JWT。
        warm(922001, "CUSTOMER_SERVICE");
        // 断言 用户账户数据库记录等于 1。
        assertThat(jdbc.update("UPDATE sys_user SET deleted_at=UTC_TIMESTAMP(3) WHERE id=922001")).isEqualTo(1);
        // 场景 warm-jwt-current-user-soft-deleted：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { call("warm-jwt-current-user-soft-deleted", PATH, cs, 403); }
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        finally { jdbc.update("UPDATE sys_user SET deleted_at=NULL WHERE id=922001"); }
        // 场景 current-user-soft-delete-restored：发送该步骤的真实业务请求并保留响应供后续核对。
        total("current-user-soft-delete-restored", "", cs, 5);

        // 先访问认证路径预热权限状态，确保后续用例覆盖已有缓存或 JWT。
        warm(922001, "CUSTOMER_SERVICE");
        // 断言 角色数据库记录等于 1。
        assertThat(jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='CUSTOMER_SERVICE'")).isEqualTo(1);
        // 场景 warm-jwt-current-role-disabled：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { call("warm-jwt-current-role-disabled", PATH, cs, 403); }
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        finally { jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='CUSTOMER_SERVICE'"); }
        // 场景 current-role-restored：发送该步骤的真实业务请求并保留响应供后续核对。
        total("current-role-restored", "", cs, 5);

        // 先访问认证路径预热权限状态，确保后续用例覆盖已有缓存或 JWT。
        warm(922001, "CUSTOMER_SERVICE");
        // 切换测试用户当前数据库角色。
        replaceRole("CUSTOMER_SERVICE", "PRODUCT_OPERATOR");
        // 场景 warm-jwt-current-role-assignment-revoked：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { call("warm-jwt-current-role-assignment-revoked", PATH, cs, 403); }
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        finally { replaceRole("PRODUCT_OPERATOR", "CUSTOMER_SERVICE"); }
        // 场景 current-role-assignment-restored：发送该步骤的真实业务请求并保留响应供后续核对。
        total("current-role-assignment-restored", "", cs, 5);

        // 先访问认证路径预热权限状态，确保后续用例覆盖已有缓存或 JWT。
        warm(922001, "CUSTOMER_SERVICE");
        // 断言 权限定义数据库记录等于 1。
        assertThat(jdbc.update("UPDATE sys_permission SET permission_code=? WHERE permission_code='cs-conversation:read'",
                // 断言 上一行选定的业务结果等于 1。
                REVOKED_PERMISSION)).isEqualTo(1);
        // 场景 warm-jwt-current-permission-revoked：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { call("warm-jwt-current-permission-revoked", PATH, cs, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        finally { restorePermission(); }
        // 场景 current-permission-restored：发送该步骤的真实业务请求并保留响应供后续核对。
        total("current-permission-restored", "", cs, 5);

        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String custom = loginAccount("support_queue_custom");
        // 场景 explicit-custom-role-can-read-queue：发送该步骤的真实业务请求并保留响应供后续核对。
        total("explicit-custom-role-can-read-queue", "", custom, 5);
        // 先访问认证路径预热权限状态，确保后续用例覆盖已有缓存或 JWT。
        warm(CUSTOM_USER, CUSTOM_ROLE_CODE);
        // 保存 当前状态，供后续测试步骤使用。
        var current = rbac.find(CUSTOM_USER).orElseThrow();
        // 断言 current.roles()恰好按顺序包含 CUSTOM_ROLE_CODE。
        assertThat(current.roles()).containsExactly(CUSTOM_ROLE_CODE);
        // 断言 current.permissions()恰好按顺序包含 "cs-conversation:read"。
        assertThat(current.permissions()).containsExactly("cs-conversation:read");
        // 记录currentAuthorityRevocations，供最终验收证据核对。
        facts.put("currentAuthorityRevocations", 5);
        // 记录explicitCustomRoleReadAllowed，供最终验收证据核对。
        facts.put("explicitCustomRoleReadAllowed", true);
    }

    // 在真实队列查询返回后，通过独立提交撤权检验最终权限复查。
    // 参数 cs：本场景传入的 String 类型参数。
    void independentCommittedRevocation(String cs) throws Exception {
        // 创建原子故障开关。
        AtomicBoolean revokeOnce = new AtomicBoolean(true);
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(invocation -> {
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            SupportConversationPage result = (SupportConversationPage) invocation.callRealMethod();
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if (revokeOnce.compareAndSet(true, false)) {
                // 断言 result.total()等于 5。
                assertThat(result.total()).isEqualTo(5);
                // 断言 result.items()包含结果。
                assertThat(result.items()).isNotEmpty();
                // 断言 当前线程是否处于数据库事务中为真。
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                // 断言 TransactionSynchronizationManager.isCurrentTransactionReadOnly()为真。
                assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
                // 选取TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()作为断言对象，后续检查其值、状态或可见性。
                assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel())
                        // 断言 上一行选定的业务结果等于 java.sql.Connection.TRANSACTION_READ_COMMITTED。
                        .isEqualTo(java.sql.Connection.TRANSACTION_READ_COMMITTED);
                // 记录actualQueryVisibleSessionsBeforeRevocation，供最终验收证据核对。
                facts.put("actualQueryVisibleSessionsBeforeRevocation", result.total());
                // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                CompletableFuture.runAsync(this::revokeOnIndependentConnection).get(5, TimeUnit.SECONDS);
            }
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(conversations).findPage(any());
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 先访问认证路径预热权限状态，确保后续用例覆盖已有缓存或 JWT。
            warm(922001, "CUSTOMER_SERVICE");
            // 场景 committed-permission-revocation-after-real-queue-query：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
            call("committed-permission-revocation-after-real-queue-query", PATH, cs, 403);
            // 断言 revokeOnce为假。
            assertThat(revokeOnce).isFalse();
            // 断言 场景业务事实与计数含有键值 "independentRevocationCommitted", true。
            assertThat(facts).containsEntry("independentRevocationCommitted", true);
            // 记录queriedConversationsNotReturnedAfterRevocation，供最终验收证据核对。
            facts.put("queriedConversationsNotReturnedAfterRevocation", true);
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 进入需要故障恢复或异常断言保护的测试步骤。
            try { restorePermission(); }
            // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
            finally { doCallRealMethod().when(conversations).findPage(any()); }
        }
        // 场景 committed-permission-revocation-restored：发送该步骤的真实业务请求并保留响应供后续核对。
        total("committed-permission-revocation-restored", "", cs, 5);
    }

    // 用独立数据库事务提交撤权，避免同一快照掩盖权限变化。
    void revokeOnIndependentConnection() {
        // 断言 当前线程是否处于数据库事务中为假。
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        // 在独立数据库连接范围内执行操作，结束时自动释放连接。
        try (var connection = pool.getConnection(); var statement = connection.prepareStatement(
                // 补充当前合成请求、断言或证据的文本参数。
                "UPDATE sys_permission SET permission_code=? WHERE permission_code='cs-conversation:read'")) {
            // 断言 connection.getAutoCommit()为真。
            assertThat(connection.getAutoCommit()).isTrue();
            // 限制独立撤权 SQL 的等待时间，避免行锁导致测试永久挂起。
            statement.setQueryTimeout(2);
            // 把需要撤销的权限编码绑定到独立 SQL 参数，精确限定撤权范围。
            statement.setString(1, REVOKED_PERMISSION);
            // 断言 statement.executeUpdate()等于 1。
            assertThat(statement.executeUpdate()).isEqualTo(1);
            // 记录independentRevocationCommitted，供最终验收证据核对。
            facts.put("independentRevocationCommitted", true);
        // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
        } catch (java.sql.SQLException failure) {
            // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
            throw new IllegalStateException("Synthetic support permission revocation failed.", failure);
        }
    }

    // 恢复客服队列查询权限。
    void restorePermission() {
        // 更新权限定义的 permission_code='cs-conversation:read'，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE sys_permission SET permission_code='cs-conversation:read' WHERE permission_code=?", REVOKED_PERMISSION);
    }

    // 切换测试用户当前数据库角色。
    // 参数 before：操作前状态快照；after：操作后状态快照。
    void replaceRole(String before, String after) {
        // 断言 jdbc.update("""等于 1。
        assertThat(jdbc.update("""
                UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code=?)
                WHERE user_id=922001 AND role_id=(SELECT id FROM sys_role WHERE role_code=?)
                """, after, before)).isEqualTo(1);
    }

    // 先访问认证路径预热权限状态，确保后续用例覆盖已有缓存或 JWT。
    // 参数 userId：所属用户主键；role：测试使用的角色编码。
    void warm(long userId, String role) {
        // 保存 cached，供后续测试步骤使用。
        var cached = rbac.find(userId).orElseThrow();
        // 断言 cached.roles()包含 role。
        assertThat(cached.roles()).contains(role);
        // 断言 cached.permissions()包含 "cs-conversation:read"。
        assertThat(cached.permissions()).contains("cs-conversation:read");
    }

    // 写入本场景需要的合成业务数据与权限夹具。
    void fixtures() {
        // 保存 当前主体的角色集合，供后续测试步骤使用。
        String[] roles = {"CUSTOMER_SERVICE", "PLATFORM_ADMIN", "CUSTOMER", "PRODUCT_OPERATOR"};
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for (int i=0;i<roles.length;i++) {
            // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic queue','ACTIVE')",
                    // 按应用密码编码器生成合成用户的口令散列，以走真实登录校验。
                    922001+i, "support_queue_"+i, passwords.encode(PASSWORD));
            // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?", 922001+i, roles[i]);
        }
        // 向角色写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (?,?,'Synthetic support reader','ACTIVE')",
                // 绑定本次调用的参数：CUSTOM_ROLE, CUSTOM_ROLE_CODE；所属方、记录范围和预期值由当前场景明确给定。
                CUSTOM_ROLE, CUSTOM_ROLE_CODE);
        // 补入角色权限关联，建立本场景需要的当前权限。
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT ?,id FROM sys_permission WHERE permission_code='cs-conversation:read'",
                // 绑定本次调用的参数：CUSTOM_ROLE；所属方、记录范围和预期值由当前场景明确给定。
                CUSTOM_ROLE);
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,'support_queue_custom',?,'Synthetic custom reader','ACTIVE')",
                // 按应用密码编码器生成合成用户的口令散列，以走真实登录校验。
                CUSTOM_USER, passwords.encode(PASSWORD));
        // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (?,?)", CUSTOM_USER, CUSTOM_ROLE);
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for (long id=922101;id<=922108;id++) {
            // 向聊天会话写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("""
                    INSERT INTO ai_chat_session(id,session_no,user_id,title,status,last_message_at)
                    VALUES (?,?,922003,'synthetic-private-title-13800138000','ACTIVE','2026-10-20 10:00:00.123')
                    """, id, no(id));
        }
        // 更新聊天会话的 status='CLOSED'，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ai_chat_session SET status='CLOSED' WHERE id=922102");
        // 更新聊天会话的 status='DELETED'，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ai_chat_session SET status='DELETED' WHERE id=922104");
        // 更新聊天会话的 deleted_at=UTC_TIMESTAMP(3)，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ai_chat_session SET deleted_at=UTC_TIMESTAMP(3) WHERE id=922105");
        // 更新聊天会话的 user_id=NULL,guest_key_hash=UNHEX(SHA2('synthetic-guest',256)),expires_at=DATE_SUB(UTC_TIMESTA…，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ai_chat_session SET user_id=NULL,guest_key_hash=UNHEX(SHA2('synthetic-guest',256)),expires_at=DATE_SUB(UTC_TIMESTAMP(3),INTERVAL 1 SECOND) WHERE id=922106");
        // 写入可见或已删除的客服消息夹具。
        message(922201,922101,1,no(922301),false); message(922202,922102,1,no(922302),false);
        // 写入可见或已删除的客服消息夹具。
        message(922207,922107,1,no(922307),false); message(922208,922107,2,null,false);
        // 更新聊天消息的 status='STREAMING'，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ai_chat_message SET status='STREAMING' WHERE id=922208");
        // 写入可见或已删除的客服消息夹具。
        message(922209,922108,1,null,true);
        // 写入检索路由、命中数和错误原因等客服观测夹具。
        trace(922301,922101,922201,"KNOWLEDGE",1,null);
        // 写入检索路由、命中数和错误原因等客服观测夹具。
        trace(922302,922102,922202,"ORDER",0,"MCP_TIMEOUT");
        // 写入检索路由、命中数和错误原因等客服观测夹具。
        trace(922307,922107,922207,"KNOWLEDGE",1,null);
        // 逐个处理 List.of(new long[]{922401,922201,1},new long[]{922402,922202,-1},new long[]{922407,922207,-1}，验证每条记录或等待每个并发结果。
        for (long[] f : List.of(new long[]{922401,922201,1},new long[]{922402,922202,-1},new long[]{922407,922207,-1})) {
            // 向消息反馈写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT INTO ai_message_feedback(id,message_id,user_id,rating,comment) VALUES (?,?,922003,?,'synthetic-private-feedback')",f[0],f[1],f[2]);
        }
        // 向ai_mcp_call 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_mcp_call(id,trace_pk,tool_id,tool_version_id,args_hash,status,result_code)
                SELECT 922501,922301,v.tool_id,v.id,UNHEX(SHA2('synthetic',256)),'SUCCESS','OK'
                FROM ai_mcp_tool_version v ORDER BY v.id LIMIT 1
                """);
        // 断言 ai_mcp_call 表记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_mcp_call WHERE id=922501", Integer.class)).isEqualTo(1);
    }
    // 写入可见或已删除的客服消息夹具。
    // 参数 id：当前操作的业务主键；session：当前会话标识与 Cookie；sequence：SSE 事件的确定序号；trace：追踪编号或客服路由夹具信息；deleted：是否构造软删除记录。
    void message(long id,long session,int sequence,String trace,boolean deleted) {
        // 向聊天消息写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_chat_message(id,message_no,session_id,sequence_no,sender_type,content,content_hash,trace_id,deleted_at)
                VALUES (?,?,?,?,'ASSISTANT','synthetic-private-content',UNHEX(SHA2('synthetic',256)),?,?)
                """,id,no(id),session,sequence,trace,deleted?java.sql.Timestamp.valueOf("2026-10-20 11:00:00"):null);
    }
    // 写入检索路由、命中数和错误原因等客服观测夹具。
    // 参数 id：当前操作的业务主键；session：当前会话标识与 Cookie；message：目标消息编号或合成内容；route：检索使用的业务路由；count：预期数量或重试次数；error：合成业务错误码。
    void trace(long id,long session,long message,String route,int count,String error) {
        // 向ai_trace 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO ai_trace(id,trace_id,session_id,assistant_message_id,route,status,query_hash,evidence_count,error_code) VALUES (?,?,?,?,?,'COMPLETED',UNHEX(SHA2('synthetic',256)),?,?)",
                // 把测试主键格式化为固定长度业务编号。
                id,no(id),session,message,route,count,error);
    }
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    // 参数 number：夹具或工作进程序号。
    String login(int number) throws Exception {
        // 返回loginAccount("support_queue_"+number)，供场景后续操作或断言复用。
        return loginAccount("support_queue_"+number);
    }
    // 登录指定合成账户并提取访问令牌。
    // 参数 account：合成登录账号。
    String loginAccount(String account) throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login"))
                // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
                .timeout(Duration.ofSeconds(10)).header("Content-Type","application/json")
                // 设置实际 HTTP 方法与请求体，保持测试通过真实协议入口执行。
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account",account,"password",PASSWORD)))).build();
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var response=http.send(req,HttpResponse.BodyHandlers.ofString());
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        observations.add(Map.of("case","login","status",response.statusCode()));
        // 断言 HTTP 响应状态码等于 200。
        assertThat(response.statusCode()).isEqualTo(200);
        // 返回data(response)中的 访问令牌，供场景后续操作或断言复用。
        return data(response).path("accessToken").asText();
    }
    // 核对客服队列在给定筛选条件下的总数。
    // 参数 name：验收步骤名称；query：查询筛选参数；token：当前身份的 Bearer 令牌，空值表示匿名；count：预期数量或重试次数。
    void total(String name,String query,String token,int count) throws Exception {
        // 断言 data(call(name,PATH+query,token,200))中的 总条数等于 count。
        assertThat(data(call(name,PATH+query,token,200)).path("total").asInt()).as(name).isEqualTo(count);
    }
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；status：预期 HTTP 状态码。
    HttpResponse<String> call(String name,String path,String token,int status) throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));
        // 仅在提供身份令牌时添加 Bearer 认证头。
        if(token!=null)request.header("Authorization","Bearer "+token);
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        observations.add(Map.of("case",name,"status",response.statusCode()));
        // 断言 HTTP 响应状态码等于 status。
        assertThat(response.statusCode()).as(name).isEqualTo(status);
        // 按 (status == 200) 条件决定是否处理当前请求或退出等待。
        if (status == 200) assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        assertThat(response.body()).doesNotContain("synthetic-private", PASSWORD, "13800138000", "guest_key", "password_hash", "jdbc:", "synthetic-test", "Hikari");
        // 当 status >= 400 成立时进入该场景分支。
        if (status >= 400) {
            // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
            var body = JSON.readTree(response.body());
            // 断言 响应业务数据为真。
            assertThat(body.path("data").isNull() || body.path("data").isMissingNode()).as(name+" has no data").isTrue();
            // 断言 请求负载中的 code等于 "ERR-003"。
            if (status == 403) assertThat(body.path("code").asText()).isEqualTo("ERR-003");
            // 断言 请求负载中的 code等于 "ERR-009"。
            if (status == 503) assertThat(body.path("code").asText()).isEqualTo("ERR-009");
            // 断言 HTTP 响应的响应内容不泄露或不包含 "sessionNo", no(922101), no(922108)。
            assertThat(response.body()).doesNotContain("sessionNo", no(922101), no(922108));
        }
        // 返回HTTP 响应，供场景后续操作或断言复用。
        return response;
    }
    // 解析统一响应包并返回 data 业务节点。
    // 参数 response：实际 HTTP 响应。
    JsonNode data(HttpResponse<String> response) throws Exception { return JSON.readTree(response.body()).path("data"); }
    // 把测试主键格式化为固定长度业务编号。
    // 参数 id：当前操作的业务主键。
    String no(long id) { return String.format(Locale.ROOT,"%026d",id); }
}
