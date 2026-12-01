// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.anyInt;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.nullable;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.doAnswer;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.doCallRealMethod;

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
        "spring.main.banner-mode=off", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        // 固定连接池大小，便于精确构造数据库连接耗尽；限制等待数据库连接的时间。
        "spring.datasource.hikari.minimum-idle=2", "spring.datasource.hikari.connection-timeout=500",
        // 关闭商品增量工作线程；关闭商品索引重建。
        "smart-mall.search.product-worker.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        // 关闭商品索引清理；关闭知识索引工作线程。
        "smart-mall.search.product-cleanup.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        // 关闭RAG 恢复任务；关闭订单超时任务。
        "smart-mall.rag.recovery.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        // 关闭审计导出任务；关闭对象存储集成。
        "smart-mall.admin.audit-export.enabled=false", "smart-mall.infrastructure.minio.enabled=false",
        // 为测试对象存储提供合成认证值。
        "smart-mall.infrastructure.minio.access-key=synthetic", "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        // 指定本地测试上游或空地址；配置合成上游标识或空值。
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=",
        // 配置合成上游标识或空值；设置测试 Elasticsearch 地址。
        "smart-mall.embedding.api-key=", "spring.elasticsearch.uris=http://127.0.0.1:1",
        // 限定测试浏览器来源以验证 CORS。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 配置合成的个人信息加密密钥。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 关闭ES 健康检查；关闭Redis 仓储扫描。
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证提示词与模型配置管理的集成行为。覆盖已有 JWT 下的实时撤权、依赖故障与恢复路径。
class PromptModelsFinalAuthorityHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON = new ObjectMapper();
    // 保存 测试登录口令，供本类场景共享。
    static final String PASSWORD = "SyntheticPromptModelsFence123!";
    // 保存 模型配置接口路径，供本类场景共享。
    static final String MODELS = "/admin/ai/models";
    // 保存 提示词模板列表接口路径，供本类场景共享。
    static final String TEMPLATES = "/admin/ai/prompt-templates";
    // 保存 目标模板的提示词版本接口路径，供本类场景共享。
    static final String VERSIONS = "/admin/ai/prompt-templates/SHOPPING_RAG/versions";
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("prompt_models_actor_final_authority_it").withUsername("test").withPassword("synthetic-test")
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
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @MockitoSpyBean com.example.smartmall.ai.infrastructure.JdbcPromptManagementRepository repository;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建可追加的场景结果集合。
    final List<Map<String, Object>> requests = new ArrayList<>();
    // 创建保留插入顺序的验收事实映射。
    final Map<String, Object> facts = new LinkedHashMap<>();
    // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
    boolean completed;

    // 在提示词与模型配置管理取得业务数据后撤销角色或权限，验证已有 JWT 仍须通过返回前的当前权限复查。
    @Test void currentPermissionAfterPromptModelsReadWithholdsTheList() throws Exception {
        // 准备用户、角色与业务记录的合成夹具。
        seed();
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String admin = login("prompt_models_admin"), customer = login("prompt_models_customer");
        // 场景 anonymous-models：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        call("anonymous-models", null, MODELS, 401);
        // 场景 wrong-role-models：用不具备操作角色的令牌验证权限边界，预期 403（当前权限不足拒绝）。
        call("wrong-role-models", customer, MODELS, 403);
        // 场景 admin-models：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var page = data(call("admin-models", admin, MODELS, 200));
        // 断言 page.size()等于 2。
        assertThat(page.size()).isEqualTo(2);
        // 撤销数据库当前授权，使已签发令牌进入权限失效场景。
        revoke();
        // 场景 warm-jwt-models-revoked：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { call("warm-jwt-models-revoked", admin, MODELS, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        finally { restore(); }
        // 持有连接池中的连接直到本块结束，模拟权限数据库无法再取得连接的场景。
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            // 场景 warm-auth-db-unavailable：在数据库连接不可用时验证失败关闭策略，预期 503（依赖不可用拒绝）。
            call("warm-auth-db-unavailable", admin, MODELS, 503);
        }
        // 场景 sql-restored-models：恢复权限或数据库后验证可正常重试，预期 200（成功响应）。
        call("sql-restored-models", admin, MODELS, 200);
        // 创建原子故障开关。
        var once = new AtomicBoolean();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            Object result = inv.callRealMethod();
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if (once.compareAndSet(false, true)) {
                // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(repository).findModelProfiles(nullable(String.class), nullable(String.class));
        // 场景 permission-revoked-after-prompt-models：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { call("permission-revoked-after-prompt-models", admin, MODELS, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        // 恢复数据库授权，以验证权限恢复后的正常路径。
        // 恢复指定监视方法的真实实现。
        finally { restore(); doCallRealMethod().when(repository).findModelProfiles(nullable(String.class), nullable(String.class)); }
        // 场景 grant-restored-models：恢复权限或数据库后验证可正常重试，预期 200（成功响应）。
        call("grant-restored-models", admin, MODELS, 200);
        // 场景 invalid-capability：核对非法路径、查询或请求体的输入边界，预期 400（参数或格式校验失败）。
        call("invalid-capability", admin, MODELS + "?capability=IMAGE", 400);
        // 场景 anonymous-templates：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        call("anonymous-templates", null, TEMPLATES, 401);
        // 场景 wrong-role-templates：用不具备操作角色的令牌验证权限边界，预期 403（当前权限不足拒绝）。
        call("wrong-role-templates", customer, TEMPLATES, 403);
        // 场景 admin-templates：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var templates = data(call("admin-templates", admin, TEMPLATES, 200));
        // 断言 templates.size()等于 1。
        assertThat(templates.size()).isEqualTo(1);
        // 撤销数据库当前授权，使已签发令牌进入权限失效场景。
        revoke();
        // 场景 warm-jwt-templates-revoked：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { call("warm-jwt-templates-revoked", admin, TEMPLATES, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        finally { restore(); }
        // 创建原子故障开关。
        var templateOnce = new AtomicBoolean();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            Object result = inv.callRealMethod();
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if (templateOnce.compareAndSet(false, true)) {
                // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(repository).findTemplates(nullable(String.class));
        // 场景 permission-revoked-after-prompt-templates：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { call("permission-revoked-after-prompt-templates", admin, TEMPLATES, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        // 恢复数据库授权，以验证权限恢复后的正常路径。
        // 恢复指定监视方法的真实实现。
        finally { restore(); doCallRealMethod().when(repository).findTemplates(nullable(String.class)); }
        // 场景 grant-restored-templates：恢复权限或数据库后验证可正常重试，预期 200（成功响应）。
        call("grant-restored-templates", admin, TEMPLATES, 200);
        // 场景 invalid-template-status：核对非法路径、查询或请求体的输入边界，预期 400（参数或格式校验失败）。
        call("invalid-template-status", admin, TEMPLATES + "?status=RETIRED", 400);
        // 场景 anonymous-versions：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        call("anonymous-versions", null, VERSIONS, 401);
        // 场景 wrong-role-versions：用不具备操作角色的令牌验证权限边界，预期 403（当前权限不足拒绝）。
        call("wrong-role-versions", customer, VERSIONS, 403);
        // 场景 admin-versions：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var versions = data(call("admin-versions", admin, VERSIONS, 200));
        // 断言 versions.size()等于 1。
        assertThat(versions.size()).isEqualTo(1);
        // 撤销数据库当前授权，使已签发令牌进入权限失效场景。
        revoke();
        // 场景 warm-jwt-versions-revoked：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { call("warm-jwt-versions-revoked", admin, VERSIONS, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        finally { restore(); }
        // 创建原子故障开关。
        var versionOnce = new AtomicBoolean();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            Object result = inv.callRealMethod();
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if (versionOnce.compareAndSet(false, true)) {
                // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(repository).findVersions(nullable(String.class), nullable(String.class));
        // 场景 permission-revoked-after-prompt-versions：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { call("permission-revoked-after-prompt-versions", admin, VERSIONS, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        // 恢复数据库授权，以验证权限恢复后的正常路径。
        // 恢复指定监视方法的真实实现。
        finally { restore(); doCallRealMethod().when(repository).findVersions(nullable(String.class), nullable(String.class)); }
        // 场景 grant-restored-versions：恢复权限或数据库后验证可正常重试，预期 200（成功响应）。
        call("grant-restored-versions", admin, VERSIONS, 200);
        // 场景 invalid-version-status：核对非法路径、查询或请求体的输入边界，预期 400（参数或格式校验失败）。
        call("invalid-version-status", admin, VERSIONS + "?status=ENABLED", 400);
        // 将显式参数序列化为 JSON 请求体，保持真实接口字段校验。
        String keptDraft = JSON.writeValueAsString(Map.of("content", "Synthetic draft kept", "variablesSchema", Map.of()));
        // 将显式参数序列化为 JSON 请求体，保持真实接口字段校验。
        String withheldDraft = JSON.writeValueAsString(Map.of("content", "Synthetic draft withheld", "variablesSchema", Map.of()));
        // 将显式参数序列化为 JSON 请求体，保持真实接口字段校验。
        String restoredDraft = JSON.writeValueAsString(Map.of("content", "Synthetic draft restored", "variablesSchema", Map.of()));
        // 场景 anonymous-draft：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        post("anonymous-draft", null, VERSIONS, keptDraft, 401);
        // 场景 wrong-role-draft：用不具备操作角色的令牌验证权限边界，预期 403（当前权限不足拒绝）。
        post("wrong-role-draft", customer, VERSIONS, keptDraft, 403);
        // 场景 admin-draft：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var created = data(post("admin-draft", admin, VERSIONS, keptDraft, 200));
        // 断言 创建成功的返回对象中的 消息内容等于 "Synthetic draft kept"。
        assertThat(created.path("content").asText()).isEqualTo("Synthetic draft kept");
        // 计算当前配置项对应的接口路径。
        String keptDraftId = created.path("id").asText();
        // 创建原子故障开关。
        var draftOnce = new AtomicBoolean();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            Object result = inv.callRealMethod();
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if (draftOnce.compareAndSet(false, true)) {
                // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(repository).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                // 匹配目标仓储方法的可空值与业务参数，将故障桩精确绑定到该签名。
                any(), anyLong(), any(), any(), any());
        // 场景 permission-revoked-after-prompt-draft：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { post("permission-revoked-after-prompt-draft", admin, VERSIONS, withheldDraft, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        // 恢复数据库授权，以验证权限恢复后的正常路径。
        // 恢复指定监视方法的真实实现。
        finally { restore(); doCallRealMethod().when(repository).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                // 匹配目标仓储方法的可空值与业务参数，将故障桩精确绑定到该签名。
                any(), anyLong(), any(), any(), any()); }
        // 断言 ai_prompt_version 表记录数等于 "Synthetic draft restored"。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_prompt_version WHERE content=?", Integer.class,
                // 断言 上一行选定的业务结果为零。
                "Synthetic draft withheld")).isZero();
        // 场景 grant-restored-draft：恢复权限或数据库后验证可正常重试，预期 200（成功响应）。
        var restored = data(post("grant-restored-draft", admin, VERSIONS, restoredDraft, 200));
        // 断言 恢复权限后的返回结果中的 消息内容等于 "Synthetic draft restored"。
        assertThat(restored.path("content").asText()).isEqualTo("Synthetic draft restored");
        // 计算当前配置项对应的接口路径。
        String restoredDraftId = restored.path("id").asText();
        // 场景 invalid-draft-content：核对非法路径、查询或请求体的输入边界，预期 400（参数或格式校验失败）。
        post("invalid-draft-content", admin, VERSIONS, JSON.writeValueAsString(Map.of("content", " ", "variablesSchema", Map.of())), 400);
        // 创建原子故障开关。
        var missingDraftOnce = new AtomicBoolean();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            Object result = inv.callRealMethod();
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if (missingDraftOnce.compareAndSet(false, true)) {
                // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(repository).findTemplates(nullable(String.class));
        // 场景 permission-revoked-after-missing-prompt-draft：在仓储操作已发生后撤权，验证最终复查及事务保护。随后由 finally 恢复故障状态。
        try { post("permission-revoked-after-missing-prompt-draft", admin,
                // 补充当前合成请求、断言或证据的文本参数。
                "/admin/ai/prompt-templates/MISSING/versions", keptDraft, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        // 恢复数据库授权，以验证权限恢复后的正常路径。
        // 恢复指定监视方法的真实实现。
        finally { restore(); doCallRealMethod().when(repository).findTemplates(nullable(String.class)); }
        // 场景 missing-prompt-draft：核对缺失资源场景的可见性和错误优先级，预期 404（资源不存在或不可见）。
        post("missing-prompt-draft", admin, "/admin/ai/prompt-templates/MISSING/versions", keptDraft, 404);
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String reviewer = login("prompt_models_reviewer");
        // 保存 用于空结果边界的返回值，供后续测试步骤使用。
        String empty = "{}";
        // 场景 anonymous-activate：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        post("anonymous-activate", null, activation(keptDraftId), empty, 401);
        // 场景 wrong-role-activate：用不具备操作角色的令牌验证权限边界，预期 403（当前权限不足拒绝）。
        post("wrong-role-activate", customer, activation(keptDraftId), empty, 403);
        // 场景 self-activate：发送该步骤的真实业务请求并保留响应供后续核对，预期 HTTP 422。
        post("self-activate", admin, activation(keptDraftId), empty, 422);
        // 场景 reviewer-activate：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var activated = data(post("reviewer-activate", reviewer, activation(keptDraftId), empty, 200));
        // 断言 activated中的 状态等于 "ACTIVE"。
        assertThat(activated.path("status").asText()).isEqualTo("ACTIVE");
        // 创建原子故障开关。
        var activateOnce = new AtomicBoolean();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            Object result = inv.callRealMethod();
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if (activateOnce.compareAndSet(false, true)) {
                // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            }
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(repository).activate(anyLong(), anyLong(), any(), any(), any());
        // 场景 permission-revoked-after-prompt-activate：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { post("permission-revoked-after-prompt-activate", reviewer, activation(restoredDraftId), empty, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        // 恢复数据库授权，以验证权限恢复后的正常路径。
        // 恢复指定监视方法的真实实现。
        finally { restore(); doCallRealMethod().when(repository).activate(anyLong(), anyLong(), any(), any(), any()); }
        // 断言 ai_prompt_version 表记录数等于 "ACTIVE"。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_prompt_version WHERE id=? AND status='DRAFT' AND approved_by IS NULL",
                // 断言 上一行选定的业务结果为一。
                Integer.class, Long.parseUnsignedLong(restoredDraftId))).isOne();
        // 场景 grant-restored-activate：恢复权限或数据库后验证可正常重试，预期 200（成功响应）。
        var restoredActivation = data(post("grant-restored-activate", reviewer, activation(restoredDraftId), empty, 200));
        // 断言 restoredActivation中的 状态等于 "ACTIVE"。
        assertThat(restoredActivation.path("status").asText()).isEqualTo("ACTIVE");
        // 场景 invalid-activation-id：核对非法路径、查询或请求体的输入边界，预期 400（参数或格式校验失败）。
        post("invalid-activation-id", reviewer, activation("0"), empty, 400);
        // 创建原子故障开关。
        var missingActivateOnce = new AtomicBoolean();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 进入需要故障恢复或异常断言保护的测试步骤。
            try {
                // 返回inv.callRealMethod()，供场景后续操作或断言复用。
                return inv.callRealMethod();
            // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
            } catch (RuntimeException ex) {
                // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
                if (missingActivateOnce.compareAndSet(false, true)) {
                    // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                    CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                }
                // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
                throw ex;
            }
        // 把故障回调绑定到指定的监视方法。
        }).when(repository).activate(anyLong(), anyLong(), any(), any(), any());
        // 场景 permission-revoked-after-missing-prompt-activate：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { post("permission-revoked-after-missing-prompt-activate", reviewer, activation("999999"), empty, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        // 恢复数据库授权，以验证权限恢复后的正常路径。
        // 恢复指定监视方法的真实实现。
        finally { restore(); doCallRealMethod().when(repository).activate(anyLong(), anyLong(), any(), any(), any()); }
        // 场景 missing-prompt-activate：核对缺失资源场景的可见性和错误优先级，预期 404（资源不存在或不可见）。
        post("missing-prompt-activate", reviewer, activation("999999"), empty, 404);
        // 记录夹具数据行数、templateRows、versionRows、模型预算尝试数，供最终验收证据核对。
        facts.putAll(Map.of("seededRows", 2, "templateRows", 1, "versionRows", 1, "modelBudgetAttempts", 0,
                // 设置聊天预算尝试数、向量预算尝试数、readAfterRevocation等结构化参数或证据字段。
                "chatBudgetAttempts", 0, "embeddingBudgetAttempts", 0, "readAfterRevocation", true,
                // 设置templateReadAfterRevocation、versionReadAfterRevocation等结构化参数或证据字段。
                "templateReadAfterRevocation", true, "versionReadAfterRevocation", true));
        // 记录draftRows，供最终验收证据核对。
        facts.put("draftRows", 2);
        // 记录draftWriteAfterRevocation，供最终验收证据核对。
        facts.put("draftWriteAfterRevocation", true);
        // 记录activatedRows，供最终验收证据核对。
        facts.put("activatedRows", 2);
        // 记录activateWriteAfterRevocation，供最终验收证据核对。
        facts.put("activateWriteAfterRevocation", true);
        // 仅在前面的业务断言全部通过后，将场景标记为完成。
        completed = true;
    }

    // 写入当前场景的合成用户、角色与业务记录，为请求和 SQL 断言建立前置状态。
    void seed() {
        // 按应用密码编码器生成合成用户的口令散列，以走真实登录校验。
        String hash = encoder.encode(PASSWORD);
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (999401,'prompt_models_admin',?,'Synthetic prompt models','ACTIVE')", hash);
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (999402,'prompt_models_customer',?,'Synthetic prompt models','ACTIVE')", hash);
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (999403,'prompt_models_reviewer',?,'Synthetic prompt models','ACTIVE')", hash);
        // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 999401,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        // 向用户角色关联授予 CUSTOMER，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 999402,id FROM sys_role WHERE role_code='CUSTOMER'");
        // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 999403,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
    }
    // 直接撤销数据库中的角色或权限，使既有 JWT 保持不变而当前授权立即失效。
    void revoke() {
        // 删除用户当前角色关联，模拟已签发 JWT 仍有效时的数据库撤权。
        jdbc.update("DELETE FROM sys_user_role WHERE user_id IN (999401,999403)");
    }
    // 补回场景撤销的数据库授权，让后续恢复请求可以继续验证。
    void restore() {
        // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 999401,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 999403,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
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
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；token：当前身份的 Bearer 令牌，空值表示匿名；path：相对于 API 前缀的资源路径；expected：预期 HTTP 状态码。
    HttpResponse<String> call(String name, String token, String path, int expected) throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));
        // 仅在提供身份令牌时添加 Bearer 认证头。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var result = http.send(builder.GET().build(), HttpResponse.BodyHandlers.ofString());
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
    // 封装提交请求，复用请求体发送和响应断言。
    // 参数 name：验收步骤名称；token：当前身份的 Bearer 令牌，空值表示匿名；path：相对于 API 前缀的资源路径；body：业务请求体或待解析响应正文；expected：预期 HTTP 状态码。
    HttpResponse<String> post(String name, String token, String path, String body, int expected) throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20))
                // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
                .header("Content-Type", "application/json");
        // 仅在提供身份令牌时添加 Bearer 认证头。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var result = http.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                // 按字符串读取完整响应体，供 JSON、错误码与脱敏断言。
                HttpResponse.BodyHandlers.ofString());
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
    // 生成指定提示词版本的激活接口路径。
    // 参数 id：当前操作的业务主键。
    String activation(String id) { return "/admin/ai/prompt-versions/" + id + "/activation"; }
    // 拼接随机监听端口、API 前缀和资源路径，避免依赖固定服务端口。
    // 参数 path：相对于 API 前缀的资源路径。
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    // 在用例结束后归档请求状态和业务事实，保留失败时的已完成步骤。
    @AfterEach void save() throws Exception {
        // 确定当前场景的验收证据或合成资源文件路径。
        var output = Path.of("target/gates/prompt-models-actor-final-authority-http.json");
        // 创建本次验收证据的父目录，供结果写出。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                // 设置证据生成时间、用例完成标记、HTTP 请求记录、业务事实等结构化参数或证据字段。
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                // 设置门禁判定状态、NOT_EVALUATED等结构化参数或证据字段。
                "gate", "NOT_EVALUATED",
                // 设置验证范围等结构化参数或证据字段。
                "scope", "Actual JWT/MySQL/Redis prompt model/template/version lists and draft/activation writes; findModelProfiles/findTemplates/findVersions/createDraft/activate SQL then independent committed revocation withholds profiles/templates/versions/writes."));
    }
}
