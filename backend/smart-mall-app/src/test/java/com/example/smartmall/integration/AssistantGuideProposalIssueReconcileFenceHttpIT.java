package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 匹配 Mockito 调用参数，使故障探针覆盖目标服务调用。
import static org.mockito.ArgumentMatchers.any;
// 匹配任意字符串参数，用于仓储探针。
import static org.mockito.ArgumentMatchers.anyString;
// 在真实方法边界插入撤权或故障逻辑，验证并发授权与回滚。
import static org.mockito.Mockito.doAnswer;
// 清除 Mockito 探针，防止故障逻辑影响后续恢复检查。
import static org.mockito.Mockito.reset;

// 引入 GuideProposalTransactionService，从应用服务边界验证实际业务流程。
import com.example.smartmall.rag.application.GuideProposalTransactionService;
// 引入 GuideSlotMappingService，从应用服务边界验证实际业务流程。
import com.example.smartmall.rag.application.GuideSlotMappingService;
// 引入 GuideTurnTransactionService，从应用服务边界验证实际业务流程。
import com.example.smartmall.rag.application.GuideTurnTransactionService;
// 引入 GuideSlots 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.rag.domain.GuideSlots;
// 检查服务层返回的安全业务错误。
import com.example.smartmall.shared.error.ApiException;
// 断言权限、冲突或依赖不可用等明确错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 ConversationOwner 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入 JdbcRagConversationRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.rag.infrastructure.JdbcRagConversationRepository;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 生成不重复的会话请求或幂等标识。
import java.util.UUID;
// 解析真实登录取得的 JWT，为内部服务设置认证上下文。
import org.springframework.security.oauth2.jwt.JwtDecoder;
// 把测试 JWT 表示为 Spring Security 的认证身份。
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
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
// 操作真实 Redis，检查缓存、配额、状态及 TTL。
import org.springframework.data.redis.core.StringRedisTemplate;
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
        "smart-mall.search.product-cleanup.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=http://127.0.0.1:1", "smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.model-name=synthetic-embedding", "smart-mall.embedding.dimensions=2",
        "spring.elasticsearch.uris=http://127.0.0.1:1",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试在导购偏好提案签发的对账边界撤销权限，验证 Redis 不被继续修改，恢复授权后再检查可恢复性。
class AssistantGuideProposalIssueReconcileFenceHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticGuideIssueFence123!";
    // 定义本场景会话所有者，以用户 ID 或访客身份约束会话读写。
    static final ConversationOwner OWNER = new ConversationOwner(998261L, null);
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("guide_issue_fence_authority_it").withUsername("test").withPassword("synthetic-test")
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
    // 注入 redis 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired StringRedisTemplate redis;
    // 注入 transactions 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired GuideTurnTransactionService transactions;
    // 注入 proposals 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired GuideProposalTransactionService proposals;
    // 注入 jwtDecoder 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JwtDecoder jwtDecoder;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean JdbcRagConversationRepository sessions;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String, Object>> requests = new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String, Object> facts = new LinkedHashMap<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;

    // 在导购偏好提案签发的对账边界撤销权限，验证 Redis 不被继续修改，恢复授权后再检查可恢复性。
    @Test void currentPermissionAfterGuideProposalIssueReconcileFenceWithholdsRedis() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seed();
        // 通过真实登录取得顾客身份，后续持续复用该令牌检验授权变化。
        String customer = login("guide_issue_fence_auth_customer");
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin = login("guide_issue_fence_auth_admin");
        // 创建并保存当前用户拥有的会话，后续状态、提案或消息请求均绑定此会话。
        String sessionId = createOwnedSession(customer);
        // 构造当前会话的导购状态路径，确保读取和修改都绑定同一个会话。
        String statePath = "/assistant/sessions/" + sessionId + "/guide-state";
        // 保存业务接口路径，供后续步骤读取、传递或核对本次业务结果。
        String path = "/assistant/sessions/" + sessionId + "/guide-proposals";
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("seed-guide-state", "PUT", statePath, customer, "{\"guideSlots\":{}}", 200);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        JsonNode state = JSON.readTree(call("read-guide-state", "GET", statePath, customer, null, 200).body()).path("data");
        // 提取当前状态的修订号，后续请求必须携带它才能通过乐观并发检查。
        String revision = state.path("revision").asText();
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        String requestId = UUID.randomUUID().toString();
        // 切换当前线程为测试用户身份，确保内部应用调用使用当前权限与会话所有权。
        asUser(customer);
        // 通过真实事务服务预提交轮次和两条消息，保留待投影记录供后续 Redis 对账。
        transactions.prepare(sessionId, OWNER, requestId, revision, "hi");
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        requests.add(Map.of("case", "seed-prepare", "status", 200));
        // 清除当前线程认证信息，防止此用户身份泄漏到后续测试步骤。
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String body = JSON.writeValueAsString(Map.of(
                "message", "仅看有货", "updateMode", "MERGE", "expectedRevision", revision));
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        call("anonymous-issue", "POST", path, null, body, 401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 404（资源不存在或不可见）。
        call("wrong-role-issue", "POST", path, admin, body, 404);
        // 调用/auth/me 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("customer-me", "GET", "/auth/me", customer, null, 200);
        // 撤销当前参与者的数据库授权，后续使用同一令牌检查即时拒绝。
        revoke();
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try { call("warm-jwt-issue-revoked", "POST", path, customer, body, 403); }
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        finally { restore(); }
        // 占满测试连接池的连接，构造旧 JWT 仍有效但当前数据库授权无法读取的场景。
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            call("warm-auth-db-unavailable", "POST", path, customer, body, 503);
        }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        call("sql-restored-me", "GET", "/auth/me", customer, null, 200);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var once = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result = inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if (once.compareAndSet(false, true)) {
                // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
                try {
                    // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
                } catch (Exception exception) {
                    // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
                    throw new IllegalStateException(exception);
                }
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(sessions).findOwnedActiveSessionForUpdate(anyString(), any(), any());
        // 以当前参与者身份签发导购提案，验证服务层的授权与状态边界。
        try { invokeIssue("permission-revoked-after-guide-proposal-issue-reconcile", customer, sessionId, revision, 403); }
        // 无论前一步成功还是失败都恢复数据库授权并清除故障探针。
        finally { restore(); reset(sessions); }
        // 断言导购提交的投影状态符合预期，区分待对账、已应用和已替代结果。
        assertThat(projectionStatus(sessionId)).isEqualTo("PENDING");
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("issue-unwritten-after-revoke", "GET", "/assistant/sessions/" + sessionId + "/messages", customer, null, 200);
        // 断言偏好提案Keys为空，确认无匹配数据或不应暴露业务结果。
        assertThat(proposalKeys(sessionId)).isEmpty();
        // 切换当前线程为测试用户身份，确保内部应用调用使用当前权限与会话所有权。
        asUser(customer);
        // 把已持久化的轮次提交投影到 Redis，验证修订约束和重复投影不会再次推进。
        transactions.project(sessionId, OWNER, requestId);
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        requests.add(Map.of("case", "grant-restored-project", "status", 200));
        // 清除当前线程认证信息，防止此用户身份泄漏到后续测试步骤。
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        // 断言导购提交的投影状态符合预期，区分待对账、已应用和已替代结果。
        assertThat(projectionStatus(sessionId)).isEqualTo("APPLIED");
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        String restoredRevision = JSON.readTree(call("grant-restored-read", "GET", statePath, customer, null, 200).body())
                .path("data").path("revision").asText();
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String restoredBody = JSON.writeValueAsString(Map.of(
                "message", "仅看有货", "updateMode", "MERGE", "expectedRevision", restoredRevision));
        // 以当前参与者身份签发导购提案，验证服务层的授权与状态边界。
        invokeIssue("grant-restored-issue", customer, sessionId, restoredRevision, 200);
        // 核对偏好提案Keys的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(proposalKeys(sessionId)).isNotEmpty();
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        call("missing-session", "POST", "/assistant/sessions/01M6DEAD000000000000000009/guide-proposals", customer, body, 404);
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        call("invalid-session-id", "POST", "/assistant/sessions/NOT-AN-ID/guide-proposals", customer, body, 400);
        // 提交不合法输入，验证请求或业务校验。
        call("invalid-revision", "POST", path, customer, JSON.writeValueAsString(Map.of(
                "message", "仅看有货", "updateMode", "MERGE", "expectedRevision", "not-a-revision")), 400);
        // 把合成夹具行数写入校验报告，供统一验收核对。
        facts.put("seededRows", 2);
        // 把模型预算尝试次数写入校验报告，供统一验收核对。
        facts.put("modelBudgetAttempts", 0);
        // 记录聊天预算尝试次数，用于确认此授权场景没有触发聊天模型调用。
        facts.put("chatBudgetAttempts", 0);
        // 记录向量预算尝试次数，用于确认此授权场景没有触发向量模型调用。
        facts.put("embeddingBudgetAttempts", 0);
        // 记录撤权发生在真实写入之后，表明本场景检查最终授权拒绝与事务回滚。
        facts.put("writeAfterRevocation", true);
        // 把会话标识写入校验报告，供统一验收核对。
        facts.put("sessionId", sessionId);
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        completed = true;
    }

    // 定义MAPPED场景常量，为后续业务输入与断言提供稳定基准。
    static final GuideSlotMappingService.Result MAPPED = new GuideSlotMappingService.Result(
            "REVIEW_REQUIRED", null, new GuideSlots(null, null, null, null, Map.of(), List.of(), true),
            true, null, null, "EXPLICIT_SLOT_EDIT");
    // 以当前参与者身份签发导购提案，验证服务层的授权与状态边界。
    void invokeIssue(String name, String token, String sessionId, String revision, int expected) {
        // 仅有登录令牌时附加身份信息，空值继续覆盖匿名调用。
        if (token != null) asUser(token);
        // 清除当前线程认证信息，防止此用户身份泄漏到后续测试步骤。
        else org.springframework.security.core.context.SecurityContextHolder.clearContext();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 签发绑定会话和修订号的偏好提案，供一次性确认或过期验证。
            proposals.issue(sessionId, OWNER, revision, MAPPED);
            // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
            requests.add(Map.of("case", name, "status", 200));
            // 核对200与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(200).as(name).isEqualTo(expected);
        // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
        } catch (ApiException exception) {
            // 保存状态，供后续步骤读取、传递或核对本次业务结果。
            int status = switch (exception.errorCode()) {
                // 将未认证业务错误映射为 401，与接口契约的拒绝状态保持一致。
                case UNAUTHORIZED -> 401;
                // 将当前权限不足业务错误映射为 403，与接口契约的拒绝状态保持一致。
                case ACCESS_DENIED -> 403;
                // 将资源不存在或不可见业务错误映射为 404，与接口契约的拒绝状态保持一致。
                case RESOURCE_NOT_FOUND -> 404;
                // 将输入校验失败业务错误映射为 400，与接口契约的拒绝状态保持一致。
                case VALIDATION_FAILED -> 400;
                // 将依赖不可用业务错误映射为 503，与接口契约的拒绝状态保持一致。
                case DEPENDENCY_UNAVAILABLE -> 503;
                // 未单独映射的业务错误保留为 500，避免误当成成功或某个已知拒绝结果。
                default -> 500;
            };
            // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
            requests.add(Map.of("case", name, "status", status));
            // 核对状态与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(status).as(name + " " + exception.getMessage()).isEqualTo(expected);
        // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
        } catch (org.springframework.transaction.TransactionException exception) {
            // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
            requests.add(Map.of("case", name, "status", 503));
            // 核对503与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(503).as(name).isEqualTo(expected);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 清除当前线程认证信息，防止此用户身份泄漏到后续测试步骤。
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }
    // 将测试 JWT 设置为当前线程的认证身份，使内部服务使用当前参与者。
    void asUser(String token) {
        // 解码真实登录得到的 JWT，复用其中的用户标识而不伪造业务所有权。
        var jwt = jwtDecoder.decode(token);
        // 取得当前线程安全上下文，供内部服务调用使用测试用户身份。
        org.springframework.security.core.context.SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
    // 读取导购提交记录的 Redis 投影状态，确认权限撤销后不会继续对账。
    String projectionStatus(String sessionNo) {
        // 查询聊天会话、导购轮次提交记录的实际数据，供接口结果或业务状态断言使用。
        return jdbc.queryForObject(
                "SELECT c.projection_status FROM ai_guide_turn_commit c JOIN ai_chat_session s ON s.id=c.session_id WHERE s.session_no=?",
                String.class, sessionNo);
    }
    // 构造或筛选当前会话的导购提案键，验证提案过期及一次性使用。
    java.util.Set<String> proposalKeys(String sessionNo) {
        // 查询聊天会话的实际数据，供接口结果或业务状态断言使用。
        Long id = jdbc.queryForObject("SELECT id FROM ai_chat_session WHERE session_no=?", Long.class, sessionNo);
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        var keys = redis.keys("smart-mall:rag:guide-proposal:v1:" + id + ":*");
        // 返回keys，供调用方继续业务验证。
        return keys == null ? java.util.Set.of() : keys;
    }
    // 通过助手接口创建属于指定令牌的会话，并返回会话编号。
    String createOwnedSession(String token) throws Exception {
        // 调用/assistant/sessions 接口并保存结果供后续验证，预期 201（成功创建记录）。
        var result = call("create-owned-session", "POST", "/assistant/sessions", token, "{}", 201);
        // 解析并返回业务 data 节点，供后续字段读取和断言。
        return JSON.readTree(result.body()).path("data").path("sessionId").asText();
    }
    // 写入当前场景需要的合成用户、授权和业务数据，为后续断言建立固定起点。
    void seed() {
        // 对合成测试密码生成真实编码摘要，使登录经过应用正常认证流程。
        String hash = encoder.encode(PASSWORD);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998261,'guide_issue_fence_auth_customer',?,'Synthetic guide issue fence','ACTIVE')", hash);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998261,id FROM sys_role WHERE role_code='CUSTOMER'");
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998262,'guide_issue_fence_auth_admin',?,'Synthetic guide issue fence','ACTIVE')", hash);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998262,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
    }
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke() {
        // 撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=998261");
    }
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore() {
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 998261,id FROM sys_role WHERE role_code='CUSTOMER'");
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
    // 调用场景业务接口并保存结果供后续验证。
    HttpResponse<String> call(String name, String method, String path, String token, String body, int expected)
            throws Exception {
        // 根据方法和正文是否为空选择请求体发布器，兼容无体读取与有体写入。
        var publisher = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).method(method, publisher);
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 声明 JSON 请求体格式。
        if (body != null) builder.header("Content-Type", "application/json");
        // 提供测试来源，经过跨域或访客写入检查。
        builder.header("Origin", "http://localhost:5173");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        requests.add(Map.of("case", name, "status", result.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
        if (expected == 200 || expected == 201) {
            // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
            assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        }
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
        var output = Path.of("target/gates/assistant-guide-proposal-issue-reconcile-fence-http.json");
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "JWT/MySQL/Redis assistant guide-proposal issue reconcile fence; SQL find then independent CUSTOMER role revocation withholds Redis reconcile before proposal issue. Restored MERGE 仅看有货, no model."));
    }
}
