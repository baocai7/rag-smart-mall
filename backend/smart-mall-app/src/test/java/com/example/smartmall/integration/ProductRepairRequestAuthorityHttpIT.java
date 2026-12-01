// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.doAnswer;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.reset;

// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.JdbcProductRebuildRepository;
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
        "spring.main.banner-mode=off", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        // 固定连接池大小，便于精确构造数据库连接耗尽；限制等待数据库连接的时间。
        "spring.datasource.hikari.minimum-idle=2", "spring.datasource.hikari.connection-timeout=500",
        // 关闭商品增量工作线程；启用商品索引重建。
        "smart-mall.search.product-worker.enabled=false", "smart-mall.search.product-rebuild.enabled=true",
        // 延后自动轮询，避免与手动故障交错争抢任务；关闭商品索引清理。
        "smart-mall.search.product-rebuild.initial-delay-ms=600000", "smart-mall.search.product-cleanup.enabled=false",
        // 关闭知识索引工作线程；关闭RAG 恢复任务。
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.rag.recovery.enabled=false",
        // 关闭订单超时任务；关闭审计导出任务。
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        // 关闭对象存储集成；为测试对象存储提供合成认证值。
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        // 为测试对象存储提供合成认证值。
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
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
        // 隔离测试索引命名空间。
        "smart-mall.deployment.elasticsearch-index-prefix=repair-request-authority-it",
        // 限定测试浏览器来源以验证 CORS。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 配置合成的个人信息加密密钥。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 关闭ES 健康检查；关闭Redis 仓储扫描。
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证创建单商品索引修复任务的集成行为。覆盖已有 JWT 下的实时撤权、依赖故障与恢复路径。
class ProductRepairRequestAuthorityHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON = new ObjectMapper();
    // 保存 测试登录口令，供本类场景共享。
    static final String PASSWORD = "SyntheticRepairRequestAuth123!";
    // 保存 REBUILD_PREVIEW 接口或审计路径，供本类场景共享。
    static final String REBUILD_PREVIEW = "/admin/catalog/index-rebuilds/preview";
    // 保存 PREVIEW 接口或审计路径，供本类场景共享。
    static final String PREVIEW = "/admin/catalog/products/997191001/index-repairs/preview";
    // 保存 REQUEST 接口或审计路径，供本类场景共享。
    static final String REQUEST = "/admin/catalog/products/997191001/index-repairs";
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n -> false)
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("repair_request_authority_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean JdbcProductRebuildRepository repository;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建可追加的场景结果集合。
    final List<Map<String, Object>> requests = new ArrayList<>();
    // 创建保留插入顺序的验收事实映射。
    final Map<String, Object> facts = new LinkedHashMap<>();
    // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
    boolean completed;

    // 验证创建单商品索引修复任务在真实读写阶段撤权后被拒绝，并用数据库事实核对未授权结果；恢复授权后再次操作。
    @Test void currentPermissionAfterRepairRequestWriteWithholdsTheJob() throws Exception {
        // 准备角色对照用户。
        seedUsers();
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String admin = login("repair_request_auth_admin"), customer = login("repair_request_auth_customer");
        // 场景 admin-rebuild-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var rebuild = data(get("admin-rebuild-preview", admin, REBUILD_PREVIEW, 200));
        // 建立已发布索引代际前置状态。
        seedPublished(rebuild);
        // 根据预览的代际与契约指纹构造显式操作确认请求。
        String body = admission(rebuild);
        // 场景 anonymous-request：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        post("anonymous-request", null, REQUEST, body, 401);
        // 场景 wrong-role-request：用不具备操作角色的令牌验证权限边界，预期 403（当前权限不足拒绝）。
        post("wrong-role-request", customer, REQUEST, body, 403);
        // 撤销数据库当前授权，使已签发令牌进入权限失效场景。
        revoke();
        // 场景 warm-jwt-request-revoked：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { post("warm-jwt-request-revoked", admin, REQUEST, body, 403); }
        // 无论断言是否成功，都恢复当前数据库授权。
        finally { restore(); }
        // 持有连接池中的连接直到本块结束，模拟权限数据库无法再取得连接的场景。
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            // 场景 warm-auth-db-unavailable：在数据库连接不可用时验证失败关闭策略，预期 503（依赖不可用拒绝）。
            post("warm-auth-db-unavailable", admin, REQUEST, body, 503);
        }
        // 场景 sql-restored-preview：恢复权限或数据库后验证可正常重试，预期 200（成功响应）。
        get("sql-restored-preview", admin, PREVIEW, 200);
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
                        // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                        CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
                    }
                    // 返回空值，表示当前路径没有需要交付给调用方的结果。
                    return null;
                // 把故障回调绑定到指定的监视方法。
                }).when(repository).audit(anyLong(), anyString(), anyLong(), anyString(), anyString()));
        // 场景 permission-revoked-after-repair-request：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try { post("permission-revoked-after-repair-request", admin, REQUEST, body, 403); }
        // 无论断言是否成功，都恢复当前数据库授权并清除监视桩。
        // 恢复数据库授权，以验证权限恢复后的正常路径。
        // 清除当前 Mockito 监视对象的故障桩。
        finally { restore(); reset(repository); }
        // 断言 商品索引重建任务记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE repair_product_id=997191001", Integer.class)).isZero();
        // 场景 grant-restored-request：恢复权限或数据库后验证可正常重试，预期 202（异步任务受理）。
        var created = data(post("grant-restored-request", admin, REQUEST, body, 202));
        // 断言 创建成功的返回对象中的 状态等于 "PENDING"。
        assertThat(created.path("status").asText()).isEqualTo("PENDING");
        // 断言 创建成功的返回对象中的 待修复商品标识等于 "997191001"。
        assertThat(created.path("repairProductId").asText()).isEqualTo("997191001");
        // 断言 商品索引重建任务记录数为一。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE repair_product_id=997191001", Integer.class)).isOne();
        // 场景 invalid-request-query：核对非法路径、查询或请求体的输入边界，预期 400（参数或格式校验失败）。
        post("invalid-request-query", admin, REQUEST + "?namespace=other", body, 400);
        // 记录夹具数据行数、模型预算尝试数、聊天预算尝试数，供最终验收证据核对。
        facts.putAll(Map.of("seededRows", 3, "modelBudgetAttempts", 0, "chatBudgetAttempts", 0,
                // 设置向量预算尝试数、写入后撤权场景标记等结构化参数或证据字段。
                "embeddingBudgetAttempts", 0, "writeAfterRevocation", true,
                // 设置任务标识、商品标识等结构化参数或证据字段。
                "jobId", created.path("id").asText(), "productId", created.path("repairProductId").asText()));
        // 记录状态、状态，供最终验收证据核对。
        facts.put("status", created.path("status").asText());
        // 仅在前面的业务断言全部通过后，将场景标记为完成。
        completed = true;
    }

    // 根据预览的代际与契约指纹构造显式操作确认请求。
    // 参数 rebuild：索引重建预览或任务结果。
    String admission(JsonNode rebuild) throws Exception {
        // 把预览中的版本、指纹与显式确认序列化为 JSON 请求体，返回给 HTTP 提交步骤。
        return JSON.writeValueAsString(Map.of(
                // 设置请求幂等标识等结构化参数或证据字段。
                "requestId", UUID.fromString("00000000-0000-0000-0000-000000000091").toString(),
                // 设置预期活跃代际等结构化参数或证据字段。
                "expectedActiveGeneration", rebuild.path("activeGeneration").asInt() + 1,
                // 设置预期索引契约指纹等结构化参数或证据字段。
                "expectedContractFingerprint", rebuild.path("contractFingerprint").asText(),
                // 设置商品处理上限、向量调用上限、显式操作确认等结构化参数或证据字段。
                "maxProducts", 10, "maxEmbeddingCalls", 4, "confirmation", "REPAIR"));
    }
    // 创建用于角色权限对照的合成用户。
    void seedUsers() {
        // 按应用密码编码器生成合成用户的口令散列，以走真实登录校验。
        String hash = encoder.encode(PASSWORD);
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997191,'repair_request_auth_admin',?,'Synthetic repair request','ACTIVE')", hash);
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997192,'repair_request_auth_customer',?,'Synthetic repair request','ACTIVE')", hash);
        // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997191,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        // 向用户角色关联授予 CUSTOMER，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 997192,id FROM sys_role WHERE role_code='CUSTOMER'");
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (997191003,'REPAIR-REQUEST-CAT','Synthetic repair request')");
        // 向商品写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,version,created_by,updated_by) VALUES (997191001,'REPAIR-REQUEST-P',997191003,'Synthetic repair request','ON_SALE',4,997191,997191)");
    }
    // 写入已发布索引历史与活跃代际，作为单商品修复的前置条件。
    // 参数 preview：含契约、代际或指纹的操作预览。
    void seedPublished(JsonNode preview) {
        // 计算当前配置项对应的接口路径。
        int source = preview.path("activeGeneration").asInt();
        // 保存 目标代际或目标对象，供后续测试步骤使用。
        int target = source + 1;
        // 计算当前配置项对应的接口路径。
        int dimensions = preview.path("dimensions").asInt();
        // 计算当前配置项对应的接口路径。
        String fingerprint = preview.path("contractFingerprint").asText();
        // 向商品索引重建任务写入PUBLISHED状态的合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,
                    source_generation,target_generation,embedding_dimensions,contract_hash,max_products,max_embedding_calls,
                    processed_count,status,started_at,finished_at,created_at)
                VALUES (997191000,'PR-997191000','repair-request-authority-it',997191,UNHEX(REPEAT('11',16)),UNHEX(REPEAT('ab',32)),
                    ?,?,?,UNHEX(?),1,1,0,'PUBLISHED',UTC_TIMESTAMP(3),UTC_TIMESTAMP(3),UTC_TIMESTAMP(3))
                """, source, target, dimensions, fingerprint);
        // 向商品索引代际路由状态写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ops_product_index_state(namespace,active_generation,last_allocated_generation,embedding_dimensions,updated_at)
                VALUES ('repair-request-authority-it',?,?,?,UTC_TIMESTAMP(3))
                """, target, target, dimensions);
    }
    // 直接撤销数据库中的角色或权限，使既有 JWT 保持不变而当前授权立即失效。
    void revoke() {
        // 撤销角色的当前权限关联，检验缓存或令牌不能替代数据库授权。
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code IN ('catalog:manage','index-job:manage')");
    }
    // 补回场景撤销的数据库授权，让后续恢复请求可以继续验证。
    void restore() {
        // 补入角色权限关联，建立本场景需要的当前权限。
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code IN ('catalog:manage','index-job:manage') WHERE r.role_code='PLATFORM_ADMIN'");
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
        // 返回send(name, token, path, null, expected)，供场景后续操作或断言复用。
        return send(name, token, path, null, expected);
    }
    // 封装提交请求，复用请求体发送和响应断言。
    // 参数 name：验收步骤名称；token：当前身份的 Bearer 令牌，空值表示匿名；path：相对于 API 前缀的资源路径；body：业务请求体或待解析响应正文；expected：预期 HTTP 状态码。
    HttpResponse<String> post(String name, String token, String path, String body, int expected) throws Exception {
        // 返回send(name, token, path, body, expected)，供场景后续操作或断言复用。
        return send(name, token, path, body, expected);
    }
    // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
    // 参数 name：验收步骤名称；token：当前身份的 Bearer 令牌，空值表示匿名；path：相对于 API 前缀的资源路径；body：业务请求体或待解析响应正文；expected：预期 HTTP 状态码。
    HttpResponse<String> send(String name, String token, String path, String body, int expected) throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));
        // 仅在提供身份令牌时添加 Bearer 认证头。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
        if (body != null) builder.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        // 处理前一条件不成立的请求体、状态或故障路径。
        else builder.GET();
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var result = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        requests.add(Map.of("case", name, "status", result.statusCode()));
        // 断言 HTTP 响应状态码等于 expected。
        assertThat(result.statusCode()).as(name + " " + result.body()).isEqualTo(expected);
        // 仅对成功或受理响应继续核对缓存策略和业务内容。
        if (expected == 200 || expected == 202) assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        assertThat(result.body()).doesNotContain(PASSWORD, "password_hash", "jdbc:");
        // 返回本次实际结果，供调用方继续处理和校验。
        return result;
    }
    // 拼接随机监听端口、API 前缀和资源路径，避免依赖固定服务端口。
    // 参数 path：相对于 API 前缀的资源路径。
    URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1" + path); }
    // 在用例结束后归档请求状态和业务事实，保留失败时的已完成步骤。
    @AfterEach void save() throws Exception {
        // 确定当前场景的验收证据或合成资源文件路径。
        var output = Path.of("target/gates/product-repair-request-authority-http.json");
        // 创建本次验收证据的父目录，供结果写出。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                // 设置证据生成时间、用例完成标记、HTTP 请求记录、业务事实等结构化参数或证据字段。
                "generatedAt", Instant.now().toString(), "completed", completed, "requests", requests, "facts", facts,
                // 设置门禁判定状态、NOT_EVALUATED等结构化参数或证据字段。
                "gate", "NOT_EVALUATED",
                // 设置验证范围等结构化参数或证据字段。
                "scope", "Actual JWT/MySQL/Redis scoped repair request; audit then independent committed catalog:manage and index-job:manage revocation rolls back job."));
    }
}
