// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 com.example.smartmall.auth.domain.AccessTokenIssuer，用于本场景的依赖装配。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入 com.example.smartmall.auth.domain.RbacCache，用于本场景的依赖装配。
import com.example.smartmall.auth.domain.RbacCache;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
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
// 引入 Java 独立数据库连接和 SQL 故障控制工具。
import java.sql.Connection;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.params.ParameterizedTest;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.params.provider.CsvSource;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 随机端口读取支持。
import org.springframework.boot.test.web.server.LocalServerPort;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 测试上下文生命周期隔离支持。
import org.springframework.test.annotation.DirtiesContext;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 使用真实签名 JWT、数据库角色权限、Redis 与 HTTP，不注入测试认证或业务替身。
/** Real signed JWT, database RBAC, Redis and HTTP; no injected test authentication or business mocks. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 为测试设置整体执行期限，防止并发或流式等待永久阻塞。
@Timeout(30)
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // 关闭测试启动横幅；限制测试日志级别。
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        // 固定连接池大小，便于精确构造数据库连接耗尽。
        "spring.datasource.hikari.maximum-pool-size=3", "spring.datasource.hikari.minimum-idle=1",
        // 关闭RAG 恢复任务；关闭知识索引工作线程。
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        // 关闭商品增量工作线程；关闭订单超时任务。
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        // 限定测试浏览器来源以验证 CORS。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 配置合成的个人信息加密密钥。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 关闭ES 健康检查；关闭Redis 仓储扫描。
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证角色权限、资源归属和禁用账户的集成行为。
class RoleAccessGateIT {
    // 保存 ROLES，供本类场景共享。
    private static final List<String> ROLES = List.of("CUSTOMER", "CUSTOMER_SERVICE", "PRODUCT_OPERATOR", "FULFILLMENT_OPERATOR", "PLATFORM_ADMIN");
    // 保存 被测接口基础路径，供本类场景共享。
    private static final long BASE = 917_000L;
    // 创建 JSON 编解码器。
    private static final ObjectMapper JSON = new ObjectMapper();
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("role_gate_it").withUsername("test").withPassword("synthetic-test");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 将下面的方法作为容器连接参数的动态配置来源。
    @DynamicPropertySource
    // 注册测试依赖的动态地址及合成安全配置。
    // 参数 r：动态配置注册器或当前响应。
    static void properties(DynamicPropertyRegistry r) {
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
    // 从测试上下文注入并发任务线程池。
    @Autowired HikariDataSource pool;
    // 从测试上下文注入测试 JWT 签发器。
    @Autowired AccessTokenIssuer issuer;
    // 从测试上下文注入权限缓存或结果缓存。
    @Autowired RbacCache cache;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建保留插入顺序的验收事实映射。
    final Map<String, String> tokens = new LinkedHashMap<>();
    // 创建可追加的场景结果集合。
    static final List<Map<String, Object>> observations = new ArrayList<>();

    // 在每个用例前准备隔离状态。
    @BeforeEach
    // 写入本场景需要的合成业务数据与权限夹具。
    void fixtures() {
        // 逐个处理 ROLES，验证每条记录或等待每个并发结果。
        for (String role : ROLES) {
            // 按测试角色在固定主键段中定位对应的合成用户。
            long id = userId(role);
            // 保存 验收用例名称，供后续测试步骤使用。
            String name = "role_gate_" + role.toLowerCase(Locale.ROOT);
            // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT IGNORE INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, ?, 'unused', 'Synthetic role', 'ACTIVE')", id, name);
            // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
            jdbc.update("INSERT IGNORE INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = ?", id, role);
            // 失效该用户缓存，要求后续认证读取禁用状态或当前数据库角色。
            cache.invalidate(id);
            // 故意在签名令牌中声明与数据库分配不同的角色，以验证当前授权以数据库为准。
            // Deliberately advertise roles other than the database assignment.
            // 记录当前业务事实。
            tokens.put(role, issuer.issue(id, name, role.equals("PLATFORM_ADMIN")
                    // 补充当前表达式的条件或值，使该测试分支与前面的业务状态对应。
                    ? List.of("CUSTOMER") : List.of("PLATFORM_ADMIN", "CUSTOMER", "FULFILLMENT_OPERATOR")).value());
        }
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT IGNORE INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, 'role_gate_other', 'unused', 'Other synthetic', 'ACTIVE')", BASE + 10);
        // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT IGNORE INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'CUSTOMER'", BASE + 10);
    }

    // 按下面的数据组合重复运行角色边界测试。
    @ParameterizedTest
    // 给参数化测试提供角色、允许路径和拒绝路径等对照组合。
    @CsvSource({
        // 补充当前合成请求、断言或证据的文本参数。
        "CUSTOMER,/api/v1/cart,/api/v1/admin/platform/model-budget",
        // 补充当前合成请求、断言或证据的文本参数。
        "CUSTOMER_SERVICE,/api/v1/admin/cs/faqs,/api/v1/admin/warehouses",
        // 补充当前合成请求、断言或证据的文本参数。
        "PRODUCT_OPERATOR,/api/v1/admin/products,/api/v1/admin/platform/model-budget",
        // 补充当前合成请求、断言或证据的文本参数。
        "FULFILLMENT_OPERATOR,/api/v1/admin/warehouses,/api/v1/admin/cs/faqs",
        // 补充当前合成请求、断言或证据的文本参数。
        "PLATFORM_ADMIN,/api/v1/admin/platform/model-budget,/api/v1/cart"
    })
    // 让令牌声明与数据库角色冲突，验证实际允许与拒绝由当前数据库角色决定。
    // 参数 role：测试使用的角色编码；allowed：该角色允许访问的路径；forbidden：该角色应拒绝访问的路径。
    void databaseRolesControlNormalAndForbiddenHttpDespiteConflictingTokenClaims(String role, String allowed, String forbidden) throws Exception {
        // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        assertResponse(role + ":normal", request("GET", allowed, tokens.get(role), null), 200, "0");
        // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        assertResponse(role + ":vertical", request("GET", forbidden, tokens.get(role), null), 403, "ERR-003");
    }

    // 按下面的数据组合重复运行角色边界测试。
    @ParameterizedTest
    // 给参数化测试提供角色、允许路径和拒绝路径等对照组合。
    @CsvSource({"CUSTOMER,/api/v1/cart", "CUSTOMER_SERVICE,/api/v1/admin/cs/faqs",
        // 补充当前合成请求、断言或证据的文本参数。
        "PRODUCT_OPERATOR,/api/v1/admin/products", "FULFILLMENT_OPERATOR,/api/v1/admin/warehouses",
        // 补充当前合成请求、断言或证据的文本参数。
        "PLATFORM_ADMIN,/api/v1/admin/platform/model-budget"})
    // 在授权未预热且连接池耗尽时，逐角色验证授权失败关闭。
    // 参数 role：测试使用的角色编码；path：相对于 API 前缀的资源路径。
    void coldAuthorizationFailsClosedForEachRoleWhenDatabasePoolIsUnavailable(String role, String path) throws Exception {
        // 失效该用户缓存，要求后续认证读取禁用状态或当前数据库角色。
        cache.invalidate(userId(role));
        // 创建可追加的场景结果集合。
        List<Connection> held = new ArrayList<>();
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
            for (int i = 0; i < pool.getMaximumPoolSize(); i++) held.add(pool.getConnection());
            // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
            var unavailable = request("GET", path, tokens.get(role), null);
            // 同时核对 HTTP 状态、业务错误码与响应隐私边界。
            assertResponse(role + ":dependency", unavailable, 503, "ERR-009");
            // 断言 unavailable.headers().firstValue("Retry-After")包含 "1"。
            assertThat(unavailable.headers().firstValue("Retry-After")).contains("1");
            // 要求成功响应带 no-store，避免浏览器缓存权限相关业务数据。
            assertThat(unavailable.headers().firstValue("Cache-Control")).contains("no-store");
            // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
            assertThat(unavailable.body()).doesNotContain("jdbc:mysql", "HikariPool", "synthetic-test");
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 逐个处理 held) connection.close()，验证每条记录或等待每个并发结果。
            for (Connection connection : held) connection.close();
        }
        // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        assertResponse(role + ":recovery", request("GET", path, tokens.get(role), null), 200, "0");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证游客可浏览公开商品，但不能进入购物车与管理接口。
    void guestCanBrowseButCannotEnterCartOrAdmin() throws Exception {
        // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        assertResponse("guest:normal", request("GET", "/api/v1/products", null, null), 200, "0");
        // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        assertResponse("guest:customer-denied", request("GET", "/api/v1/cart", null, null), 401, "ERR-004");
        // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        assertResponse("guest:admin-denied", request("GET", "/api/v1/admin/cs/faqs", null, null), 401, "ERR-004");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证顾客不能读取或删除其他顾客的收货地址。
    void customerCannotReadOrDeleteOtherCustomersAddress() throws Exception {
        // 保存 其他用户访问令牌，供后续测试步骤使用。
        String other = issuer.issue(BASE + 10, "role_gate_other", List.of("CUSTOMER")).value();
        // 将显式参数序列化为 JSON 请求体，保持真实接口字段校验。
        String body = JSON.writeValueAsString(Map.of("receiver", "Synthetic receiver", "phone", "13800138000",
                // 设置provinceCode、cityCode、districtCode、detail、默认地址标记等结构化参数或证据字段。
                "provinceCode", "110000", "cityCode", "110100", "districtCode", "110105", "detail", "Synthetic road 1", "isDefault", true));
        // 以 POST 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        var created = request("POST", "/api/v1/users/me/addresses", other, body);
        // 同时核对 HTTP 状态、业务错误码与响应隐私边界。
        assertResponse("owner:created", created, 201, "0");
        // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
        String id = JSON.readTree(created.body()).path("data").path("id").asText();
        // 保存 own，供后续测试步骤使用。
        String own = tokens.get("CUSTOMER");
        // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        var list = request("GET", "/api/v1/users/me/addresses", own, null);
        // 同时核对 HTTP 状态、业务错误码与响应隐私边界。
        assertResponse("owner:filtered", list, 200, "0");
        // 断言 响应业务数据为空集合或空值。
        assertThat(JSON.readTree(list.body()).path("data")).isEmpty();
        // 以 DELETE 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        assertResponse("owner:foreign-delete", request("DELETE", "/api/v1/users/me/addresses/" + id, own, null), 404, "ERR-005");
        // 断言 sys_user_address 表记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_address WHERE id = ? AND deleted_at IS NULL", Integer.class, Long.parseLong(id))).isEqualTo(1);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 禁用账户并失效权限缓存，验证尚未过期的签名令牌也不能继续访问。
    void disabledAccountCannotUseStillValidSignedTokenAfterCacheInvalidation() throws Exception {
        // 按测试角色在固定主键段中定位对应的合成用户。
        long id = userId("CUSTOMER_SERVICE");
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
            assertResponse("disabled:warm", request("GET", "/api/v1/admin/cs/faqs", tokens.get("CUSTOMER_SERVICE"), null), 200, "0");
            // 更新用户账户的 status = 'DISABLED'，构造当前测试需要的状态或故障条件。
            jdbc.update("UPDATE sys_user SET status = 'DISABLED' WHERE id = ?", id);
            // 失效该用户缓存，要求后续认证读取禁用状态或当前数据库角色。
            cache.invalidate(id);
            // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
            assertResponse("disabled:denied", request("GET", "/api/v1/admin/cs/faqs", tokens.get("CUSTOMER_SERVICE"), null), 401, "ERR-004");
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 更新用户账户的 status = 'ACTIVE'，构造当前测试需要的状态或故障条件。
            jdbc.update("UPDATE sys_user SET status = 'ACTIVE' WHERE id = ?", id);
            // 失效该用户缓存，要求后续认证读取禁用状态或当前数据库角色。
            cache.invalidate(id);
        }
    }

    // 按测试角色在固定主键段中定位对应的合成用户。
    // 参数 role：测试使用的角色编码。
    private long userId(String role) { return BASE + ROLES.indexOf(role) + 1; }
    // 发送指定会话 API 方法、正文和游客凭证，并可携带 Last-Event-ID 申请回放。
    // 参数 method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文。
    private HttpResponse<String> request(String method, String path, String token, String body) throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(10));
        // 仅在提供身份令牌时添加 Bearer 认证头。
        if (token != null) b.header("Authorization", "Bearer " + token);
        // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
        if (body != null) b.header("Content-Type", "application/json");
        // 返回client.send(b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.…，供场景后续操作或断言复用。
        return client.send(b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
    // 同时核对 HTTP 状态、业务错误码与响应隐私边界。
    // 参数 name：验收步骤名称；r：动态配置注册器或当前响应；status：预期状态或记录的业务状态；code：预期业务错误码。
    private void assertResponse(String name, HttpResponse<String> r, int status, String code) throws Exception {
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        observations.add(Map.of("case", name, "status", r.statusCode()));
        // 断言 HTTP 响应状态码等于 status。
        assertThat(r.statusCode()).as(name).isEqualTo(status);
        // 断言 JSON.readTree(r.body())中的 code等于 code。
        assertThat(JSON.readTree(r.body()).path("code").asText()).as(name + " code").isEqualTo(code);
    }
    // 在本类全部用例后释放共享资源。
    @AfterAll
    // 归档角色边界请求与故障结果，保留实际 HTTP 验证证据。
    static void writeObservations() throws Exception {
        // 确定当前场景的验收证据或合成资源文件路径。
        Path output = Path.of(System.getProperty("smartmall.gate.role-output", "target/gates/role-http.json"));
        // 创建本次验收证据的父目录，供结果写出。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of("scope", "Real HTTP/JWT/MySQL/Redis; synthetic users only; no business mocks", "observations", observations));
    }
}
