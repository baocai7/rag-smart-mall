// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.doAnswer;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.doNothing;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.reset;

// 引入 com.example.smartmall.file.domain.ObjectStorage，用于本场景的依赖装配。
import com.example.smartmall.file.domain.ObjectStorage;
// 引入文件及基础设施端口相关类型，供当前集成场景装配与验证。
import com.example.smartmall.file.infrastructure.JdbcFileObjectWriteRepository;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Java 接口与签名地址构造工具。
import java.net.URI;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.HttpClient;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.HttpRequest;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.HttpResponse;
// 引入 Java 测试字节流与本地响应处理工具。
import java.nio.charset.StandardCharsets;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.Files;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.Path;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Instant;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.ArrayList;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.LinkedHashMap;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.List;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.Map;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.UUID;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.CompletableFuture;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.TimeUnit;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.AfterEach;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.Test;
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
import org.springframework.transaction.PlatformTransactionManager;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.support.TransactionTemplate;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // 关闭测试启动横幅；限制测试日志级别；固定连接池大小，便于精确构造数据库连接耗尽。
        "spring.main.banner-mode=off", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=3",
        // 固定连接池大小，便于精确构造数据库连接耗尽；限制等待数据库连接的时间。
        "spring.datasource.hikari.minimum-idle=3", "spring.datasource.hikari.connection-timeout=500",
        // 关闭商品增量工作线程；关闭商品索引重建。
        "smart-mall.search.product-worker.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        // 关闭商品索引清理。
        "smart-mall.search.product-cleanup.enabled=false",
        // 关闭知识索引工作线程；关闭RAG 恢复任务。
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.rag.recovery.enabled=false",
        // 关闭订单超时任务；关闭审计导出任务。
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        // 关闭对象存储集成；为测试对象存储提供合成认证值。
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        // 为测试对象存储提供合成认证值。
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        // 固定 smart-mall.infrastructure.minio.bucket 的测试值为 synthetic-product-media。
        "smart-mall.infrastructure.minio.bucket=synthetic-product-media",
        // 指定本地测试上游或空地址；配置合成上游标识或空值。
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        // 指定本地测试上游或空地址；配置合成上游标识或空值。
        "smart-mall.embedding.base-url=http://127.0.0.1:1", "smart-mall.embedding.api-key=synthetic-placeholder",
        // 固定合成向量模型名称；固定测试向量维度以匹配索引契约。
        "smart-mall.embedding.model-name=synthetic-embedding", "smart-mall.embedding.dimensions=2",
        // 固定测试向量维度以匹配索引契约。
        "smart-mall.search.product.embedding-dimensions=2", "smart-mall.search.knowledge.embedding-dimensions=2",
        // 设置测试 Elasticsearch 地址。
        "spring.elasticsearch.uris=http://127.0.0.1:1",
        // 限定测试浏览器来源以验证 CORS。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 配置合成的个人信息加密密钥。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 关闭ES 健康检查；关闭Redis 仓储扫描。
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证商品媒体文件上传的集成行为。覆盖已有 JWT 下的实时撤权、依赖故障与恢复路径。
class ProductMediaUploadFinalAuthorityHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON = new ObjectMapper();
    // 保存 测试登录口令，供本类场景共享。
    static final String PASSWORD = "SyntheticMediaUploadFence123!";
    // 保存 被测 HTTP 资源路径，供本类场景共享。
    static final String PATH = "/admin/files/product-media";
    // 保存 列表接口路径，供本类场景共享。
    static final String LIST = "/admin/categories";
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("media_upload_final_authority_it").withUsername("test").withPassword("synthetic-test")
            // 设置容器启动参数。
            .withCommand("--log-bin-trust-function-creators=1");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            // 只使用本地已有镜像；将容器服务端口映射到宿主随机端口。
            .withImagePullPolicy(n -> false).withExposedPorts(6379);
    // 把容器实际地址和合成 JWT 密钥注册为 Spring 测试配置。
    // 参数 r：动态配置注册器或当前响应。
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        // 使用测试 MySQL 容器的 JDBC 地址。
        r.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 使用测试数据库用户名。
        r.add("spring.datasource.username", MYSQL::getUsername);
        // 使用容器合成数据库口令。
        r.add("spring.datasource.password", MYSQL::getPassword);
        // 使用 Redis 容器实际宿主地址。
        r.add("spring.data.redis.host", REDIS::getHost);
        // 使用 Redis 映射到宿主机的端口。
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 配置测试 Redis 认证参数。
        r.add("spring.data.redis.password", () -> "");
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
    @Autowired PasswordEncoder encoder;
    // 从测试上下文注入用于独立连接和连接池耗尽场景的数据源。
    @Autowired javax.sql.DataSource dataSource;
    // 从测试上下文注入Spring 事务管理器。
    @Autowired PlatformTransactionManager transactions;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @MockitoSpyBean JdbcFileObjectWriteRepository files;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @MockitoSpyBean ObjectStorage objectStorage;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建可追加的场景结果集合。
    final List<Map<String, Object>> requests = new ArrayList<>();
    // 创建保留插入顺序的验收事实映射。
    final Map<String, Object> facts = new LinkedHashMap<>();
    // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
    boolean completed;

    // 验证商品媒体文件上传在真实读写阶段撤权后被拒绝，并用数据库事实核对未授权结果；恢复授权后再次操作。
    @Test void currentPermissionAfterProductMediaUploadWithholdsTheRow() throws Exception {
        // 创建管理员与无权限用户。
        seedActors();
        // 把故障回调绑定到指定的监视方法。
        doNothing().when(objectStorage).put(anyString(), anyString(), any(Path.class), anyString());
        // 把故障回调绑定到指定的监视方法。
        doNothing().when(objectStorage).delete(anyString(), anyString());
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String admin = login("media_upload_fence_admin");
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String customer = login("media_upload_fence_customer");
        // 场景 admin-list：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        get("admin-list", admin, LIST, 200);
        // 场景 anonymous-upload：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        upload("anonymous-upload", null, "cover.png", 401);
        // 场景 wrong-role-upload：用不具备操作角色的令牌验证权限边界，预期 403（当前权限不足拒绝）。
        upload("wrong-role-upload", customer, "cover.png", 403);
        // 撤销数据库当前授权，使已签发令牌进入权限失效场景。
        revoke();
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try { upload("warm-jwt-upload-revoked", admin, "cover.png", 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        finally { restore(); }
        // 持有连接池中的连接直到本块结束，模拟权限数据库无法再取得连接的场景。
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection();
                // 占用独立数据库连接，或建立独立事务来固定权限与连接池故障窗口。
                var c = dataSource.getConnection()) {
            // 场景 warm-auth-db-unavailable：在数据库连接不可用时验证失败关闭策略，预期 503（依赖不可用拒绝）。
            upload("warm-auth-db-unavailable", admin, "cover.png", 503);
        }
        // 场景 sql-restored-list：恢复权限或数据库后验证可正常重试，预期 200（成功响应）。
        get("sql-restored-list", admin, LIST, 200);
        // 创建原子故障开关。
        var once = new AtomicBoolean();
        // 建立显式 Spring 事务边界。
        new TransactionTemplate(transactions).executeWithoutResult(status ->
                // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
                doAnswer(inv -> {
                    // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
                    inv.callRealMethod();
                    // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
                    if (once.compareAndSet(false, true)) {
                        // 进入需要故障恢复或异常断言保护的测试步骤。
                        try {
                            // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                            CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                        // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
                        } catch (Exception exception) {
                            // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
                            throw new IllegalStateException(exception);
                        }
                    }
                    // 返回空值，表示当前路径没有需要交付给调用方的结果。
                    return null;
                // 把故障回调绑定到指定的监视方法。
                }).when(files).insertUploading(anyLong(), anyString(), anyString(), anyString(), anyString(),
                        // 匹配目标仓储方法的可空值与业务参数，将故障桩精确绑定到该签名。
                        anyLong(), any(byte[].class), anyLong()));
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try { upload("permission-revoked-after-product-media-upload", admin, "cover.png", 403); }
        // 无论断言是否成功，都恢复当前数据库授权并清除监视桩。
        // 恢复数据库授权，以验证权限恢复后的正常路径。
        // 清除当前 Mockito 监视对象的故障桩。
        finally { restore(); reset(files); }
        // 断言 活跃记录数为零。
        assertThat(activeCount()).isZero();
        // 场景 grant-restored-upload：恢复权限或数据库后验证可正常重试，预期 201（创建成功）。
        var created = data(upload("grant-restored-upload", admin, "cover.png", 201));
        // 断言 创建成功的返回对象中的 originalName等于 "cover.png"。
        assertThat(created.path("originalName").asText()).isEqualTo("cover.png");
        // 断言 创建成功的返回对象中的 状态等于 "ACTIVE"。
        assertThat(created.path("status").asText()).isEqualTo("ACTIVE");
        // 断言 活跃记录数为一。
        assertThat(activeCount()).isOne();
        // 场景 invalid-upload-file：核对非法路径、查询或请求体的输入边界，预期 HTTP 422。
        upload("invalid-upload-file", admin, "../cover.png", 422);
        // 记录夹具数据行数、模型预算尝试数、聊天预算尝试数，供最终验收证据核对。
        facts.putAll(Map.of("seededRows", 2, "modelBudgetAttempts", 0, "chatBudgetAttempts", 0,
                // 设置向量预算尝试数、写入后撤权场景标记等结构化参数或证据字段。
                "embeddingBudgetAttempts", 0, "writeAfterRevocation", true,
                // 设置originalName等结构化参数或证据字段。
                "originalName", "cover.png"));
        // 记录文件标识、文件标识，供最终验收证据核对。
        facts.put("fileId", created.path("fileId").asText());
        // 记录状态、ACTIVE，供最终验收证据核对。
        facts.put("status", "ACTIVE");
        // 仅在前面的业务断言全部通过后，将场景标记为完成。
        completed = true;
    }

    // 统计当前活跃记录，验证拒绝请求未激活新数据。
    int activeCount() {
        // 执行当前场景的数据库语句，建立或核对持久化前置状态。
        return jdbc.queryForObject(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT COUNT(*) FROM sys_file_object WHERE created_by=998811 AND original_name='cover.png' AND status='ACTIVE'",
                // 指定 SQL 结果映射类型，并绑定当前业务主键。
                Integer.class);
    }
    // 创建合成操作者并分配测试角色，区分合法操作者与无权限用户。
    void seedActors() {
        // 按应用密码编码器生成合成用户的口令散列，以走真实登录校验。
        String hash = encoder.encode(PASSWORD);
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998811,'media_upload_fence_admin',?,'Synthetic media upload fence','ACTIVE')", hash);
        // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998811,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998812,'media_upload_fence_customer',?,'Synthetic media upload fence','ACTIVE')", hash);
        // 向用户角色关联授予 CUSTOMER，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998812,id FROM sys_role WHERE role_code='CUSTOMER'");
    }
    // 直接撤销数据库中的角色或权限，使既有 JWT 保持不变而当前授权立即失效。
    void revoke() {
        // 删除用户当前角色关联，模拟已签发 JWT 仍有效时的数据库撤权。
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=998811");
    }
    // 补回场景撤销的数据库授权，让后续恢复请求可以继续验证。
    void restore() {
        // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 998811,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
    }
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    // 参数 account：合成登录账号。
    String login(String account) throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var request = HttpRequest.newBuilder(uri("/auth/login")).timeout(Duration.ofSeconds(10))
                // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
                .header("Content-Type", "application/json")
                // 设置实际 HTTP 方法与请求体，保持测试通过真实协议入口执行。
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account", account, "password", PASSWORD))))
                // 完成不可变 HTTP 请求构造，供客户端发送。
                .build();
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var result = http.send(request, HttpResponse.BodyHandlers.ofString());
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        requests.add(Map.of("case", "login-" + account, "status", result.statusCode()));
        // 断言 HTTP 响应状态码等于 200。
        assertThat(result.statusCode()).isEqualTo(200);
        // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
        return JSON.readTree(result.body()).path("data").path("accessToken").asText();
    }
    // 解析统一响应包并返回 data 业务节点。
    // 参数 response：实际 HTTP 响应。
    JsonNode data(HttpResponse<String> response) throws Exception { return JSON.readTree(response.body()).path("data"); }
    // 封装读取请求，复用身份传递和响应断言。
    // 参数 name：验收步骤名称；token：当前身份的 Bearer 令牌，空值表示匿名；path：相对于 API 前缀的资源路径；expected：预期 HTTP 状态码。
    HttpResponse<String> get(String name, String token, String path, int expected) throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).GET();
        // 仅在提供身份令牌时添加 Bearer 认证头。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        requests.add(Map.of("case", name, "status", result.statusCode()));
        // 断言 HTTP 响应状态码等于 expected。
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        // 仅对成功或受理响应继续核对缓存策略和业务内容。
        if (expected == 200) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        // 返回本次实际结果，供调用方继续处理和校验。
        return result;
    }
    // 组装或发送含实际文件字节的 multipart 上传请求。
    // 参数 name：验收步骤名称；token：当前身份的 Bearer 令牌，空值表示匿名；filename：上传文件名；expected：预期业务值或 HTTP 状态。
    HttpResponse<String> upload(String name, String token, String filename, int expected) throws Exception {
        // 保存 multipart 字段分隔标记，供后续测试步骤使用。
        String boundary = "SyntheticUpload" + UUID.randomUUID().toString().replace("-", "");
        // 生成合成 PNG 字节，用于真实多段上传请求。
        byte[] png = pngBytes();
        // 保存 multipart 请求的协议头字节，供后续测试步骤使用。
        byte[] header = ("--" + boundary
                // 补充当前表达式的条件或值，使该测试分支与前面的业务状态对应。
                + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n"
                // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
                + "Content-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
        byte[] footer = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        // 保存 请求负载，供后续测试步骤使用。
        byte[] body = new byte[header.length + png.length + footer.length];
        // 按目标偏移复制 multipart 头、图像或尾部字节，形成真实上传请求体。
        System.arraycopy(header, 0, body, 0, header.length);
        // 按目标偏移复制 multipart 头、图像或尾部字节，形成真实上传请求体。
        System.arraycopy(png, 0, body, header.length, png.length);
        // 按目标偏移复制 multipart 头、图像或尾部字节，形成真实上传请求体。
        System.arraycopy(footer, 0, body, header.length + png.length, footer.length);
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var builder = HttpRequest.newBuilder(uri(PATH)).timeout(Duration.ofSeconds(20))
                // 设置测试浏览器来源，覆盖真实 CORS 或写请求来源校验。
                .header("Origin", "http://localhost:5173")
                // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                // 设置实际 HTTP 方法与请求体，保持测试通过真实协议入口执行。
                .POST(HttpRequest.BodyPublishers.ofByteArray(body));
        // 仅在提供身份令牌时添加 Bearer 认证头。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        requests.add(Map.of("case", name, "status", result.statusCode()));
        // 断言 HTTP 响应状态码等于 expected。
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        // 仅对成功或受理响应继续核对缓存策略和业务内容。
        if (expected == 201) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        // 返回本次实际结果，供调用方继续处理和校验。
        return result;
    }
    // 生成合成 PNG 字节，用于真实多段上传请求。
    byte[] pngBytes() {
        // 返回new byte[] {，供场景后续操作或断言复用。
        return new byte[] {
            // 填充 PNG 签名或图像头的固定字节，让文件识别覆盖实际签名路径。
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a,
            // 填充 PNG 签名或图像头的固定字节，让文件识别覆盖实际签名路径。
            0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52
        };
    }
    // 拼接随机监听端口、API 前缀和资源路径，避免依赖固定服务端口。
    // 参数 path：相对于 API 前缀的资源路径。
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    // 在用例结束后归档请求状态和业务事实，保留失败时的已完成步骤。
    @AfterEach void save() throws Exception {
        // 确定当前场景的验收证据或合成资源文件路径。
        var output = Path.of("target/gates/product-media-upload-actor-final-authority-http.json");
        // 创建本次验收证据的父目录，供结果写出。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                // 设置证据生成时间、用例完成标记、HTTP 请求记录、业务事实等结构化参数或证据字段。
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                // 设置门禁判定状态、NOT_EVALUATED等结构化参数或证据字段。
                "gate", "NOT_EVALUATED",
                // 设置验证范围等结构化参数或证据字段。
                "scope", "JWT/MySQL/Redis product media upload write final authority; SQL insertUploading then independent committed PLATFORM_ADMIN role revocation rolls back the ACTIVE row. No model."));
    }
}
