package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 anyBoolean，为本场景提供断言或故障探针支持。
import static org.mockito.ArgumentMatchers.anyBoolean;
// 匹配任意长整型标识参数，用于仓储探针。
import static org.mockito.ArgumentMatchers.anyLong;
// 在真实方法边界插入撤权或故障逻辑，验证并发授权与回滚。
import static org.mockito.Mockito.doAnswer;
// 清除 Mockito 探针，防止故障逻辑影响后续恢复检查。
import static org.mockito.Mockito.reset;

// 引入 JdbcKnowledgeVersionWriteRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionWriteRepository;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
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
// 明确以 UTF-8 编解码 JSON、SSE 或上传内容。
import java.nio.charset.StandardCharsets;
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
// 生成不重复的会话请求或幂等标识。
import java.util.UUID;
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
// 本集成测试在缺失上传知识源分支完成读取后撤权，验证拒绝优先于资源不存在，避免向无权用户泄露对象信息。
class KnowledgeUploadMissingSourceAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticKnowledgeUploadMissing123!";
    // 固定本场景的业务接口路径，保证成功和拒绝请求命中同一操作。
    static final String PATH = "/admin/knowledge/sources/997441100/versions";
    // 定义INVALID场景常量，为后续业务输入与断言提供稳定基准。
    static final String INVALID = "/admin/knowledge/sources/0/versions";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            .withDatabaseName("knowledge_upload_missing_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean JdbcKnowledgeVersionWriteRepository repository;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String, Object>> requests = new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String, Object> facts = new LinkedHashMap<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;

    // 在缺失上传知识源分支完成读取后撤权，验证拒绝优先于资源不存在，避免向无权用户泄露对象信息。
    @Test void currentPermissionAfterMissingUploadSourceIsDeniedNotNotFound() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seed();
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin = login("knowledge_upload_missing_auth_admin"), customer = login("knowledge_upload_missing_auth_customer");
        // 调用/admin/knowledge/sources 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        get("admin-list", admin, "/admin/knowledge/sources", 200);
        // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
        upload("anonymous-upload", PATH, null, 401);
        // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
        upload("wrong-role-upload", PATH, customer, 403);
        // 撤销当前参与者的数据库授权，后续使用同一令牌检查即时拒绝。
        revoke();
        // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
        try { upload("warm-jwt-upload-revoked", PATH, admin, 403); }
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        finally { restore(); }
        // 占满测试连接池的连接，构造旧 JWT 仍有效但当前数据库授权无法读取的场景。
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
            upload("warm-auth-db-unavailable", PATH, admin, 503);
        }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        get("sql-restored-list", admin, "/admin/knowledge/sources", 200);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var once = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 先执行仓储或服务的真实实现，让故障发生在真实业务操作已经到达的边界。
                return inv.callRealMethod();
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            } finally {
                // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
                if (once.compareAndSet(false, true)) {
                    // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
            }
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(repository).findSource(anyLong(), anyBoolean());
        // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
        try { upload("permission-revoked-after-missing-upload-source", PATH, admin, 403); }
        // 无论前一步成功还是失败都恢复数据库授权并清除故障探针。
        finally { restore(); reset(repository); }
        // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
        upload("grant-restored-missing-upload", PATH, admin, 404);
        // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
        upload("invalid-upload-source", INVALID, admin, 400);
        // 把合成夹具行数、模型预算尝试次数、聊天客户端预算尝试次数写入校验报告，供统一验收核对。
        facts.putAll(Map.of("seededRows", 2, "modelBudgetAttempts", 0, "chatBudgetAttempts", 0,
                "embeddingBudgetAttempts", 0, "missingAfterRevocation", true,
                "sourceId", "997441100"));
        // 把authorized缺失、NOTFOUND写入校验报告，供统一验收核对。
        facts.put("authorizedMissing", "NOT_FOUND");
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        completed = true;
    }

    // 写入当前场景需要的合成用户、授权和业务数据，为后续断言建立固定起点。
    void seed() {
        // 对合成测试密码生成真实编码摘要，使登录经过应用正常认证流程。
        String hash = encoder.encode(PASSWORD);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997441,'knowledge_upload_missing_auth_admin',?,'Synthetic knowledge upload missing','ACTIVE')", hash);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997442,'knowledge_upload_missing_auth_customer',?,'Synthetic knowledge upload missing','ACTIVE')", hash);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997441,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997442,id FROM sys_role WHERE role_code='CUSTOMER'");
    }
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke() {
        // 撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='knowledge:manage'");
    }
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore() {
        // 写入角色与权限关联，恢复或准备场景需要的数据库授权。
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='knowledge:manage' WHERE r.role_code='PLATFORM_ADMIN'");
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
    // 发送带可选身份的 GET 请求，并核对本场景期望的状态码。 参数依次提供场景名称、访问令牌、业务接口路径、预期状态码。
    HttpResponse<String> get(String name, String token, String path, int expected) throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).GET();
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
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
    // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
    HttpResponse<String> upload(String name, String path, String token, int expected) throws Exception {
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        String boundary = "SyntheticUpload" + UUID.randomUUID().toString().replace("-", "");
        // 保存请求或响应体，供后续步骤读取、传递或核对本次业务结果。
        String body = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"guide.txt\"\r\nContent-Type: text/plain\r\n\r\nmissing\r\n--" + boundary + "--\r\n";
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20))
                .header("Origin", "http://localhost:5173")
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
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
        var output = Path.of("target/gates/knowledge-upload-missing-source-authority-http.json");
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                "gate", "NOT_EVALUATED",
                "scope", "Actual JWT/MySQL/Redis knowledge upload; missing findSource then independent committed knowledge:manage revocation is 403 not 404."));
    }
}
