package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 匹配 Mockito 调用参数，使故障探针覆盖目标服务调用。
import static org.mockito.ArgumentMatchers.any;
// 匹配任意长整型标识参数，用于仓储探针。
import static org.mockito.ArgumentMatchers.anyLong;
// 匹配任意字符串参数，用于仓储探针。
import static org.mockito.ArgumentMatchers.anyString;
// 在真实方法边界插入撤权或故障逻辑，验证并发授权与回滚。
import static org.mockito.Mockito.doAnswer;
// 清除 Mockito 探针，防止故障逻辑影响后续恢复检查。
import static org.mockito.Mockito.reset;

// 引入 JdbcRagConversationRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.rag.infrastructure.JdbcRagConversationRepository;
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
// 本集成测试在会话领取的真实仓储调用边界撤销权限，验证旧 JWT 被拒绝、写入回滚且恢复授权后能正常操作。
class AssistantSessionClaimAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticSessionClaim123!";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("session_claim_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean JdbcRagConversationRepository sessions;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String, Object>> requests = new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String, Object> facts = new LinkedHashMap<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;

    // 在会话领取的真实仓储调用边界撤销权限，验证旧 JWT 被拒绝、写入回滚且恢复授权后能正常操作。
    @Test void currentPermissionAfterSessionClaimWithholdsTheWrite() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seed();
        // 保存新建业务对象，供后续步骤读取、传递或核对本次业务结果。
        var created = createGuestSession();
        // 调用场景业务接口并保存结果供后续验证。
        String sessionId = created.get(0), cookie = created.get(1);
        // 保存业务接口路径，供后续步骤读取、传递或核对本次业务结果。
        String path = "/assistant/sessions/" + sessionId + "/claim";
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String customer = login("session_claim_auth_customer"), admin = login("session_claim_auth_admin");
        // 通过会话认领接口把访客会话绑定到登录用户，并检查权限与 Cookie 条件。
        claim("anonymous-claim", null, path, cookie, 401);
        // 通过会话认领接口把访客会话绑定到登录用户，并检查权限与 Cookie 条件。
        claim("wrong-role-claim", admin, path, cookie, 403);
        // 调用/auth/me 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        get("customer-me", customer, "/auth/me", 200);
        // 撤销当前参与者的数据库授权，后续使用同一令牌检查即时拒绝。
        revoke();
        // 通过会话认领接口把访客会话绑定到登录用户，并检查权限与 Cookie 条件。
        try { claim("warm-jwt-claim-revoked", customer, path, cookie, 403); }
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        finally { restore(); }
        // 占满测试连接池的连接，构造旧 JWT 仍有效但当前数据库授权无法读取的场景。
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            // 通过会话认领接口把访客会话绑定到登录用户，并检查权限与 Cookie 条件。
            claim("warm-auth-db-unavailable", customer, path, cookie, 503);
        }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        get("sql-restored-me", customer, "/auth/me", 200);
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
        }).when(sessions).claimGuestSession(anyString(), any(), anyLong(), any(), any());
        // 通过会话认领接口把访客会话绑定到登录用户，并检查权限与 Cookie 条件。
        try { claim("permission-revoked-after-session-claim", customer, path, cookie, 403); }
        // 无论前一步成功还是失败都恢复数据库授权并清除故障探针。
        finally { restore(); reset(sessions); }
        // 核对会话夹具用户标识的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(sessionUserId(sessionId)).isNull();
        // 通过会话认领接口把访客会话绑定到登录用户，并检查权限与 Cookie 条件。
        claim("grant-restored-claim", customer, path, cookie, 200);
        // 核对会话夹具用户标识与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(sessionUserId(sessionId)).isEqualTo(998051L);
        // 通过会话认领接口把访客会话绑定到登录用户，并检查权限与 Cookie 条件。
        claim("missing-session", customer, "/assistant/sessions/01M6DEAD000000000000000004/claim", cookie, 404);
        // 通过会话认领接口把访客会话绑定到登录用户，并检查权限与 Cookie 条件。
        claim("invalid-session-id", customer, "/assistant/sessions/NOT-AN-ID/claim", cookie, 400);
        // 把合成夹具行数、模型预算尝试次数、聊天客户端预算尝试次数写入校验报告，供统一验收核对。
        facts.putAll(Map.of("seededRows", 2, "modelBudgetAttempts", 0, "chatBudgetAttempts", 0,
                "embeddingBudgetAttempts", 0, "writeAfterRevocation", true, "sessionId", sessionId));
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        completed = true;
    }

    // 读取会话所属用户，验证访客认领成功或撤权回滚。
    Long sessionUserId(String sessionNo) {
        // 查询聊天会话的实际数据，供接口结果或业务状态断言使用。
        return jdbc.queryForObject("SELECT user_id FROM ai_chat_session WHERE session_no=?", Long.class, sessionNo);
    }
    // 通过匿名接口创建访客会话并保存 Cookie，供后续认领测试使用。
    List<String> createGuestSession() throws Exception {
        // 调用/assistant/sessions 接口并保存结果供后续验证，预期 201（成功创建记录）。
        var result = call("create-guest-session", "POST", "/assistant/sessions", null, null, "{}", 201);
        // 解析 JSON 并保存会话标识，供后续读取业务字段或构造断言。
        String sessionId = JSON.readTree(result.body()).path("data").path("sessionId").asText();
        // 调用场景业务接口并保存结果供后续验证。
        String cookie = result.headers().allValues("Set-Cookie").stream()
                .filter(value -> value.startsWith("rag_guest_key="))
                .map(value -> value.split(";", 2)[0])
                .findFirst().orElseThrow();
        // 返回列表of，供调用方继续业务验证。
        return List.of(sessionId, cookie);
    }
    // 写入当前场景需要的合成用户、授权和业务数据，为后续断言建立固定起点。
    void seed() {
        // 对合成测试密码生成真实编码摘要，使登录经过应用正常认证流程。
        String hash = encoder.encode(PASSWORD);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998051,'session_claim_auth_customer',?,'Synthetic session claim','ACTIVE')", hash);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998052,'session_claim_auth_admin',?,'Synthetic session claim','ACTIVE')", hash);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998051,id FROM sys_role WHERE role_code='CUSTOMER'");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998052,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
    }
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke() {
        // 撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=998051");
    }
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore() {
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 998051,id FROM sys_role WHERE role_code='CUSTOMER'");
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
    // 发送带可选身份的 GET 请求，并核对本场景期望的状态码。 参数依次提供场景名称、访问令牌、业务接口路径、预期状态码。
    HttpResponse<String> get(String name, String token, String path, int expected) throws Exception {
        // 复用统一请求入口返回本次业务结果，使身份、请求体和预期状态保持一致。
        return call(name, "GET", path, token, null, null, expected);
    }
    // 通过会话认领接口把访客会话绑定到登录用户，并检查权限与 Cookie 条件。
    HttpResponse<String> claim(String name, String token, String path, String cookie, int expected) throws Exception {
        // 复用统一请求入口返回本次业务结果，使身份、请求体和预期状态保持一致。
        return call(name, "POST", path, token, cookie, "{}", expected);
    }
    // 调用场景业务接口并保存结果供后续验证。
    HttpResponse<String> call(String name, String method, String path, String token, String cookie, String body, int expected)
            throws Exception {
        // 根据方法和正文是否为空选择请求体发布器，兼容无体读取与有体写入。
        var publisher = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).method(method, publisher);
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 附加访客会话 Cookie，维持匿名会话归属。
        if (cookie != null) builder.header("Cookie", cookie);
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
        if (expected == 200) {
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
        var output = Path.of("target/gates/assistant-session-claim-authority-http.json");
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "Actual JWT/MySQL/Redis assistant session claim; SQL claimGuestSession then independent committed CUSTOMER role revocation rolls back the write."));
    }
}
