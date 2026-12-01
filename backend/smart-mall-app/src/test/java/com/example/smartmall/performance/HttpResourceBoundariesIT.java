// 声明 com.example.smartmall.performance 包，归属本机性能与资源边界测试。
package com.example.smartmall.performance;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 any，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.any;
// 静态引入 verify，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.verify;
// 静态引入 times，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.times;
// 静态引入 when，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.when;

// 引入 ClientAddressFingerprintService，用于项目内模块类型。
import com.example.smartmall.auth.application.ClientAddressFingerprintService;
// 引入 ReplaceUserRolesCommand，用于项目内模块类型。
import com.example.smartmall.auth.application.ReplaceUserRolesCommand;
// 引入 UserRoleAdministrationService，用于项目内模块类型。
import com.example.smartmall.auth.application.UserRoleAdministrationService;
// 引入 AccessTokenIssuer，用于项目内模块类型。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入 RbacCache，用于项目内模块类型。
import com.example.smartmall.auth.domain.RbacCache;
// 引入 DictionaryCache，用于项目内模块类型。
import com.example.smartmall.catalog.domain.DictionaryCache;
// 引入 HybridProductSearchService，用于项目内模块类型。
import com.example.smartmall.search.application.HybridProductSearchService;
// 引入 ProductSearchIndexContract，用于项目内模块类型。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入 ProductSearchPage，用于项目内模块类型。
import com.example.smartmall.search.domain.ProductSearchPage;
// 引入 ProductSearchIndexProvisioner，用于项目内模块类型。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入 JwtTestKeys，用于项目内模块类型。
import com.example.smartmall.test.JwtTestKeys;
// 引入 ObjectMapper，用于JSON 序列化与读取。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 HikariDataSource，用于当前实现所需的第三方类型。
import com.zaxxer.hikari.HikariDataSource;
// 引入 URI，用于URI 或 HTTP 通信。
import java.net.URI;
// 引入 HttpClient，用于URI 或 HTTP 通信。
import java.net.http.HttpClient;
// 引入 HttpRequest，用于URI 或 HTTP 通信。
import java.net.http.HttpRequest;
// 引入 HttpResponse，用于URI 或 HTTP 通信。
import java.net.http.HttpResponse;
// 引入 Files，用于字节编码与文件路径处理。
import java.nio.file.Files;
// 引入 Path，用于字节编码与文件路径处理。
import java.nio.file.Path;
// 引入 Connection，用于JDBC 数据库接口。
import java.sql.Connection;
// 引入 Duration，用于时间表示与可替换时钟。
import java.time.Duration;
// 引入 ArrayList，用于集合、空值包装或通用工具。
import java.util.ArrayList;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Map，用于集合、空值包装或通用工具。
import java.util.Map;
// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;
// 引入 Executors，用于集合、空值包装或通用工具。
import java.util.concurrent.Executors;
// 引入 TimeUnit，用于集合、空值包装或通用工具。
import java.util.concurrent.TimeUnit;
// 引入 AfterAll，用于JUnit 测试生命周期。
import org.junit.jupiter.api.AfterAll;
// 引入 BeforeEach，用于JUnit 测试生命周期。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 Timeout，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Timeout;
// 引入 Autowired，用于Spring 框架组件与集成接口。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 SpringBootTest，用于Spring 框架组件与集成接口。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 LocalServerPort，用于Spring 框架组件与集成接口。
import org.springframework.boot.test.web.server.LocalServerPort;
// 引入 StringRedisTemplate，用于Spring 框架组件与集成接口。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 DirtiesContext，用于Spring 框架组件与集成接口。
import org.springframework.test.annotation.DirtiesContext;
// 引入 DynamicPropertyRegistry，用于Spring 框架组件与集成接口。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 DynamicPropertySource，用于Spring 框架组件与集成接口。
import org.springframework.test.context.DynamicPropertySource;
// 引入 MockitoBean，用于Spring 框架组件与集成接口。
import org.springframework.test.context.bean.override.mockito.MockitoBean;
// 引入 GenericContainer，用于测试容器依赖。
import org.testcontainers.containers.GenericContainer;
// 引入 MySQLContainer，用于测试容器依赖。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Actual loopback application HTTP/SQL/Redis; search retrieval alone is synthetic. */
// 启用 Testcontainers 生命周期管理，为集成测试提供隔离依赖。
@Testcontainers
// 使用 Timeout 元数据，按注解参数配置当前类型、方法或字段。
@Timeout(20)
// 使用 DirtiesContext 元数据，按注解参数配置当前类型、方法或字段。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 为测试启动 Spring Boot 应用上下文，具体 Web 模式和配置以参数为准。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "spring.datasource.hikari.maximum-pool-size=3", "spring.datasource.hikari.minimum-idle=1",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "smart-mall.search.public-api.rate-max-requests=5", "smart-mall.search.public-api.rate-window=30s",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证 HttpResourceBoundaries 的实现、边界和失败处理；下方用例给出具体场景。
class HttpResourceBoundariesIT {
    // 定义 ADMIN 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final long ADMIN = 916_001L;
    // 定义 ACTOR 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final long ACTOR = 916_002L;
    // 定义 DICTIONARY_KEY 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String DICTIONARY_KEY = "smart-mall:catalog:dictionary:v1:PRODUCT_STATUS";
    // 定义 DICTIONARY_PATH 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String DICTIONARY_PATH = "/api/v1/dictionaries/PRODUCT_STATUS/items";
    // 定义 BUDGET_PATH 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String BUDGET_PATH = "/api/v1/admin/platform/model-budget";
    // 定义 JSON 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final ObjectMapper JSON = new ObjectMapper();
    // 定义 OBSERVATIONS 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final List<Map<String, Object>> OBSERVATIONS = new ArrayList<>();

    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 通过 `.withDatabaseName("http_resource_boundaries_it").withUsername("test").withPassword("synthetic-test")` 配置或转换当前链中的结果。
            .withDatabaseName("http_resource_boundaries_it").withUsername("test").withPassword("synthetic-test");
    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            // 通过 `.withExposedPorts(6379)` 配置或转换当前链中的结果。
            .withExposedPorts(6379);

    // 向测试上下文动态注入当前测试依赖的连接或配置属性。
    @DynamicPropertySource
    // 向当前集成测试注入隔离数据库、缓存等动态配置。
    static void properties(DynamicPropertyRegistry registry) {
        // 向当前集合加入元素：registry.add("spring.datasource.url", MYSQL::getJdbcUrl)。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 向当前集合加入元素：registry.add("spring.datasource.username", MYSQL::getUsername)。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 向当前集合加入元素：registry.add("spring.datasource.password", MYSQL::getPassword)。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 向当前集合加入元素：registry.add("spring.data.redis.host", REDIS::getHost)。
        registry.add("spring.data.redis.host", REDIS::getHost);
        // 向当前集合加入元素：registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379))。
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 向当前集合加入元素：registry.add("spring.data.redis.password", () -> "")。
        registry.add("spring.data.redis.password", () -> "");
        // 向当前集合加入元素：registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey)。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 向当前集合加入元素：registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey)。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }

    // 使用 LocalServerPort 元数据，按注解参数配置当前类型、方法或字段。
    @LocalServerPort int port;
    // 指定 Spring 使用此构造器注入依赖。
    @Autowired JdbcTemplate jdbc;
    // 指定 Spring 使用此构造器注入依赖。
    @Autowired HikariDataSource pool;
    // 指定 Spring 使用此构造器注入依赖。
    @Autowired StringRedisTemplate redis;
    // 指定 Spring 使用此构造器注入依赖。
    @Autowired RbacCache rbacCache;
    // 指定 Spring 使用此构造器注入依赖。
    @Autowired DictionaryCache dictionaries;
    // 指定 Spring 使用此构造器注入依赖。
    @Autowired AccessTokenIssuer tokens;
    // 指定 Spring 使用此构造器注入依赖。
    @Autowired UserRoleAdministrationService roles;
    // 指定 Spring 使用此构造器注入依赖。
    @Autowired ClientAddressFingerprintService fingerprints;
    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean HybridProductSearchService retrieval;
    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean ProductSearchIndexProvisioner contracts;
    // 初始化client（HttpClient），保存当前对象需要的状态。
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 保存adminToken（String）；由构造器或依赖注入提供。
    private String adminToken;

    // 在每个测试用例前准备独立的测试状态。
    @BeforeEach
    // 为 HTTP 资源边界测试准备合成业务数据与身份。
    void fixture() {
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT IGNORE INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, 'resource_admin', 'synthetic', 'Fixture', 'ACTIVE')", ADMIN);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT IGNORE INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, 'resource_actor', 'synthetic', 'Fixture', 'ACTIVE')", ACTOR);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)", ADMIN, ACTOR);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN'", ADMIN);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN'", ACTOR);
        // 使对应授权缓存失效，后续调用重新读取有效授权。
        rbacCache.invalidate(ADMIN);
        // 使对应授权缓存失效，后续调用重新读取有效授权。
        dictionaries.invalidate("PRODUCT_STATUS");
        // 通过 `redis.delete("smart-mall:rate:public-search:" + fingerprints.forPublicSearch("127.0.0.1"))` 完成当前依赖调用或数据转换。
        redis.delete("smart-mall:rate:public-search:" + fingerprints.forPublicSearch("127.0.0.1"));
        // 把 `tokens.issue(ADMIN, "resource_admin", List.of("PLATFORM_ADMIN")).value()` 保存到adminToken。
        adminToken = tokens.issue(ADMIN, "resource_admin", List.of("PLATFORM_ADMIN")).value();
        // 配置依赖桩返回指定结果：when(contracts.configuredContract()).thenReturn(new ProductSearchIndexContract("resource-http-it", …。
        when(contracts.configuredContract()).thenReturn(new ProductSearchIndexContract("resource-http-it", 1, 2));
        // 配置依赖桩返回指定结果：when(retrieval.searchKeywords(any(), any())).thenReturn(new ProductSearchPage(List.of(), 0, true, 1…。
        when(retrieval.searchKeywords(any(), any())).thenReturn(new ProductSearchPage(List.of(), 0, true, 1, 20));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证连接池耗尽时，命中字典缓存的请求仍能成功。
    void dictionaryCacheHitSucceedsWhenEveryDatabaseConnectionIsBorrowed() throws Exception {
        // 开始校验实际结果 get(DICTIONARY_PATH, null).statusCode()).isEqualTo(200)，后续链式断言给出期望。
        assertThat(get(DICTIONARY_PATH, null).statusCode()).isEqualTo(200);
        // 开始校验实际结果 redis.getExpire(DICTIONARY_KEY, TimeUnit.MILLISECONDS)).isPositive()，后续链式断言给出期望。
        assertThat(redis.getExpire(DICTIONARY_KEY, TimeUnit.MILLISECONDS)).isPositive();
        // 计算held（var）：`borrowEntirePool()`。
        var held = borrowEntirePool();
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算HTTP响应（var）：`get(DICTIONARY_PATH, null)`。
            var response = get(DICTIONARY_PATH, null);
            // 收集当前资源边界场景的连接、缓存或响应状态。
            observe("dictionary_cache_hit_saturated_pool", response);
            // 开始校验实际结果 response.statusCode()).isEqualTo(200)，后续链式断言给出期望。
            assertThat(response.statusCode()).isEqualTo(200);
        // 无论正常返回还是抛出异常，都执行此处的资源或线程上下文清理。
        } finally { release(held); }
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证 RBAC 缓存预热后，模型额度快照仍依赖当前数据库权限。
    void modelBudgetSnapshotRequiresDatabaseEvenWhenRbacCacheIsWarm() throws Exception {
        // 开始校验实际结果 get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200)，后续链式断言给出期望。
        assertThat(get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200);
        // 开始校验实际结果 rbacCache.find(ADMIN)).isPresent()，后续链式断言给出期望。
        assertThat(rbacCache.find(ADMIN)).isPresent();
        // 计算held（var）：`borrowEntirePool()`。
        var held = borrowEntirePool();
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算HTTP响应（var）：`get(BUDGET_PATH, adminToken)`。
            var response = get(BUDGET_PATH, adminToken);
            // 收集当前资源边界场景的连接、缓存或响应状态。
            observe("rbac_cache_hit_saturated_pool_model_budget_db_recheck", response);
            // 开始校验实际结果 response.statusCode()).isEqualTo(503)，后续链式断言给出期望。
            assertThat(response.statusCode()).isEqualTo(503);
            // 开始校验实际结果 response.headers().firstValue("Retry-After")).contains("1")，后续链式断言给出期望。
            assertThat(response.headers().firstValue("Retry-After")).contains("1");
            // 开始校验实际结果 response.headers().firstValue("Cache-Control")).contains("no-store")，后续链式断言给出期望。
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        // 无论正常返回还是抛出异常，都执行此处的资源或线程上下文清理。
        } finally { release(held); }
        // 开始校验实际结果 get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200)，后续链式断言给出期望。
        assertThat(get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证连接池耗尽时未缓存的授权查询返回 503，而非非法凭证。
    void uncachedAuthorizationUnderPoolSaturationReturns503RatherThanInvalidCredentials() throws Exception {
        // 开始校验实际结果 rbacCache.find(ADMIN)).isEmpty()，后续链式断言给出期望。
        assertThat(rbacCache.find(ADMIN)).isEmpty();
        // 计算held（var）：`borrowEntirePool()`。
        var held = borrowEntirePool();
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算HTTP响应（var）：`get(BUDGET_PATH, adminToken)`。
            var response = get(BUDGET_PATH, adminToken);
            // 收集当前资源边界场景的连接、缓存或响应状态。
            observe("rbac_cache_miss_saturated_pool", response);
            // 开始校验实际结果 response.statusCode()).isEqualTo(503)，后续链式断言给出期望。
            assertThat(response.statusCode()).isEqualTo(503);
            // 开始校验实际结果 response.headers().firstValue("Retry-After")).contains("1")，后续链式断言给出期望。
            assertThat(response.headers().firstValue("Retry-After")).contains("1");
            // 开始校验实际结果 response.headers().firstValue("Cache-Control")).contains("no-store")，后续链式断言给出期望。
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            // 开始校验实际结果 JSON.readTree(response.body()).path("code").asText()).isEqualTo("ERR-009")，后续链式断言给出期望。
            assertThat(JSON.readTree(response.body()).path("code").asText()).isEqualTo("ERR-009");
            // 开始校验实际结果 get(BUDGET_PATH, "invalid-synthetic-token").statusCode()).isEqualTo(401)，后续链式断言给出期望。
            assertThat(get(BUDGET_PATH, "invalid-synthetic-token").statusCode()).isEqualTo(401);
        // 无论正常返回还是抛出异常，都执行此处的资源或线程上下文清理。
        } finally { release(held); }
        // 开始校验实际结果 get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200)，后续链式断言给出期望。
        assertThat(get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证数据库依赖请求在连接池耗尽时返回可重试 503，释放连接后恢复。
    void databaseBoundHttpRequestFailsWithRetryable503AndRecoversAfterPoolRelease() throws Exception {
        // 计算held（var）：`borrowEntirePool()`。
        var held = borrowEntirePool();
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算HTTP响应（var）：`get("/api/v1/products", null)`。
            var response = get("/api/v1/products", null);
            // 收集当前资源边界场景的连接、缓存或响应状态。
            observe("catalog_saturated_pool", response);
            // 开始校验实际结果 response.statusCode()).isEqualTo(503)，后续链式断言给出期望。
            assertThat(response.statusCode()).isEqualTo(503);
            // 开始校验实际结果 response.headers().firstValue("Retry-After")).contains("1")，后续链式断言给出期望。
            assertThat(response.headers().firstValue("Retry-After")).contains("1");
            // 开始校验实际结果 response.headers().firstValue("Cache-Control")).contains("no-store")，后续链式断言给出期望。
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            // 计算错误（var）：`JSON.readTree(response.body())`。
            var error = JSON.readTree(response.body());
            // 开始校验实际结果 error.path("code").asText()).isEqualTo("ERR-009")，后续链式断言给出期望。
            assertThat(error.path("code").asText()).isEqualTo("ERR-009");
            // 开始校验实际结果 error.path("message").asText()).doesNotContain("synthetic-test", "jdbc:", "Hikari")，后续链式断言给出期望。
            assertThat(error.path("message").asText()).doesNotContain("synthetic-test", "jdbc:", "Hikari");
        // 无论正常返回还是抛出异常，都执行此处的资源或线程上下文清理。
        } finally { release(held); }
        // 开始校验实际结果 get("/api/v1/products", null).statusCode()).isEqualTo(200)，后续链式断言给出期望。
        assertThat(get("/api/v1/products", null).statusCode()).isEqualTo(200);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证过期或损坏的字典缓存从 MySQL 重新加载，并设置有限 TTL。
    void expiredAndCorruptDictionaryCacheEntriesReloadFromMysqlWithFiniteTtl() throws Exception {
        // 开始校验实际结果 get(DICTIONARY_PATH, null).statusCode()).isEqualTo(200)，后续链式断言给出期望。
        assertThat(get(DICTIONARY_PATH, null).statusCode()).isEqualTo(200);
        // 计算before（String）：`redis.opsForValue().get(DICTIONARY_KEY)`。
        String before = redis.opsForValue().get(DICTIONARY_KEY);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("UPDATE sys_dict_type SET type_name = 'Synthetic updated dictionary' WHERE type_code = 'PRODUCT_STATUS'");
        // 开始校验实际结果 get(DICTIONARY_PATH, null).body()).doesNotContain("Synthetic updated dictionary")，后续链式断言给出期望。
        assertThat(get(DICTIONARY_PATH, null).body()).doesNotContain("Synthetic updated dictionary");
        // 通过 `redis.expire(DICTIONARY_KEY, Duration.ofMillis(1))` 完成当前依赖调用或数据转换。
        redis.expire(DICTIONARY_KEY, Duration.ofMillis(1));
        // 记录单调时钟时间到deadline，供后续计算耗时。
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        // 在 `(Boolean.TRUE.equals(redis.hasKey(DICTIONARY_KEY)) && System.nanoTime() < deadline)` 成立期间重复处理当前逻辑。
        while (Boolean.TRUE.equals(redis.hasKey(DICTIONARY_KEY)) && System.nanoTime() < deadline) Thread.sleep(10);
        // 开始校验实际结果 redis.hasKey(DICTIONARY_KEY)).isFalse()，后续链式断言给出期望。
        assertThat(redis.hasKey(DICTIONARY_KEY)).isFalse();
        // 开始校验实际结果 get(DICTIONARY_PATH, null).body()).contains("Synthetic updated dictionary")，后续链式断言给出期望。
        assertThat(get(DICTIONARY_PATH, null).body()).contains("Synthetic updated dictionary");
        // 开始校验实际结果 redis.opsForValue().get(DICTIONARY_KEY)).isNotEqualTo(before)，后续链式断言给出期望。
        assertThat(redis.opsForValue().get(DICTIONARY_KEY)).isNotEqualTo(before);
        // 通过 `redis.opsForValue().set(DICTIONARY_KEY, "invalid-synthetic-json")` 完成当前依赖调用或数据转换。
        redis.opsForValue().set(DICTIONARY_KEY, "invalid-synthetic-json");
        // 开始校验实际结果 get(DICTIONARY_PATH, null).statusCode()).isEqualTo(200)，后续链式断言给出期望。
        assertThat(get(DICTIONARY_PATH, null).statusCode()).isEqualTo(200);
        // 开始校验实际结果 redis.getExpire(DICTIONARY_KEY, TimeUnit.MILLISECONDS)).isBetween(1L, 600_000L)，后续链式断言给出期望。
        assertThat(redis.getExpire(DICTIONARY_KEY, TimeUnit.MILLISECONDS)).isBetween(1L, 600_000L);
        // 开始校验实际结果 JSON.readTree(redis.opsForValue().get(DICTIONARY_KEY)).path("typeCode").asText()).isEqualTo("PRODUC…，后续链式断言给出期望。
        assertThat(JSON.readTree(redis.opsForValue().get(DICTIONARY_KEY)).path("typeCode").asText()).isEqualTo("PRODUCT_STATUS");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证角色撤销提交后，即使使用同一签名 JWT 也不能继续使用旧缓存权限。
    void committedRoleRevocationInvalidatesCachedAuthoritiesForTheSameSignedJwt() throws Exception {
        // 开始校验实际结果 get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200)，后续链式断言给出期望。
        assertThat(get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(200);
        // 开始校验实际结果 rbacCache.find(ADMIN)).isPresent()，后续链式断言给出期望。
        assertThat(rbacCache.find(ADMIN)).isPresent();
        // 计算jwt（var）：`org.springframework.security.oauth2.jwt.Jwt.withTokenValue("synthetic-actor").header("alg", "none").subject(L…`。
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("synthetic-actor")
                // 通过 `.header("alg", "none")` 配置或转换当前链中的结果。
                .header("alg", "none")
                // 通过 `.subject(Long.toUnsignedString(ACTOR))` 配置或转换当前链中的结果。
                .subject(Long.toUnsignedString(ACTOR))
                // 通过 `.claim("roles", List.of("PLATFORM_ADMIN"))` 配置或转换当前链中的结果。
                .claim("roles", List.of("PLATFORM_ADMIN"))
                // 根据前面配置创建最终对象，并结束当前构建链。
                .build();
        // 创建认证对象（var），初始化参数见当前表达式。
        var authentication = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                // 通过 `jwt, List.of(` 完成当前依赖调用或数据转换。
                jwt, List.of(
                        // 通过 `new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"),` 完成当前依赖调用或数据转换。
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"),
                        // 通过 `new org.springframework.security.core.authority.SimpleGrantedAuthority("rbac:manage")))` 完成当前依赖调用或数据转换。
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("rbac:manage")));
        // 通过 `org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(authentication)` 完成当前依赖调用或数据转换。
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(authentication);
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 通过 `roles.replaceRoles(new ReplaceUserRolesCommand(ADMIN, Set.of("CUSTOMER"), ACTOR, Set.of("PLATFORM_ADMIN")))` 完成当前依赖调用或数据转换。
            roles.replaceRoles(new ReplaceUserRolesCommand(ADMIN, Set.of("CUSTOMER"), ACTOR, Set.of("PLATFORM_ADMIN")));
        // 无论正常返回还是抛出异常，都执行此处的资源或线程上下文清理。
        } finally {
            // 通过 `org.springframework.security.core.context.SecurityContextHolder.clearContext()` 完成当前依赖调用或数据转换。
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        // 开始校验实际结果 rbacCache.find(ADMIN)).isEmpty()，后续链式断言给出期望。
        assertThat(rbacCache.find(ADMIN)).isEmpty();
        // 开始校验实际结果 get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(403)，后续链式断言给出期望。
        assertThat(get(BUDGET_PATH, adminToken).statusCode()).isEqualTo(403);
        // 开始校验实际结果 rbacCache.find(ADMIN).orElseThrow().roles()).containsExactly("CUSTOMER")，后续链式断言给出期望。
        assertThat(rbacCache.find(ADMIN).orElseThrow().roles()).containsExactly("CUSTOMER");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证实际 HTTP 搜索并发准入上限为 5，且不信任伪造转发地址。
    void concurrentRealHttpSearchAdmitsExactlyFiveAndIgnoresSpoofedForwardedAddresses() throws Exception {
        // 创建statuses（List<Integer>），初始化参数见当前表达式。
        List<Integer> statuses = new ArrayList<>();
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (var executor = Executors.newFixedThreadPool(8)) {
            // 创建开始时间（var），初始化参数见当前表达式。
            var start = new java.util.concurrent.CountDownLatch(1);
            // 创建pending（List<java.util.concurrent.Future<HttpResponse<String>>>），初始化参数见当前表达式。
            List<java.util.concurrent.Future<HttpResponse<String>>> pending = new ArrayList<>();
            // 在 `i < 20` 成立期间重复处理当前逻辑。
            for (int i = 0; i < 20; i++) {
                // 计算attempt（int）：i。
                int attempt = i;
                // 向当前集合加入元素：pending.add(executor.submit(() -> {。
                pending.add(executor.submit(() -> {
                    // 通过 `start.await()` 完成当前依赖调用或数据转换。
                    start.await();
                    // 返回 `client.send(HttpRequest.newBuilder(uri("/api/v1/search/products?q=synthetic&mode=bm25")).timeout(Duration.ofS…`，作为当前方法的处理结果。
                    return client.send(HttpRequest.newBuilder(uri("/api/v1/search/products?q=synthetic&mode=bm25"))
                            // 通过 `.timeout(Duration.ofSeconds(8)).header("X-Forwarded-For", "203.0.113." + attempt)` 配置或转换当前链中的结果。
                            .timeout(Duration.ofSeconds(8)).header("X-Forwarded-For", "203.0.113." + attempt)
                            // 通过 `.GET().build(), HttpResponse.BodyHandlers.ofString())` 配置或转换当前链中的结果。
                            .GET().build(), HttpResponse.BodyHandlers.ofString());
                }));
            }
            // 通过 `start.countDown()` 完成当前依赖调用或数据转换。
            start.countDown();
            // 逐个处理 pending 中的 HTTP请求。
            for (var request : pending) {
                // 计算HTTP响应（var）：`request.get(10, TimeUnit.SECONDS)`。
                var response = request.get(10, TimeUnit.SECONDS);
                // 向当前集合加入元素：statuses.add(response.statusCode())。
                statuses.add(response.statusCode());
                // 根据 `response.statusCode() == 429` 决定是否执行此分支。
                if (response.statusCode() == 429) {
                    // 开始校验实际结果 Long.parseLong(response.headers().firstValue("Retry-After").orElseThrow())).isBetween(1L, 30L)，后续链式断言给出期望。
                    assertThat(Long.parseLong(response.headers().firstValue("Retry-After").orElseThrow())).isBetween(1L, 30L);
                    // 开始校验实际结果 response.headers().firstValue("Cache-Control")).contains("no-store")，后续链式断言给出期望。
                    assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
                }
            }
        }
        // 开始校验实际结果 statuses.stream().filter(status -> status == 200).count()).isEqualTo(5)，后续链式断言给出期望。
        assertThat(statuses.stream().filter(status -> status == 200).count()).isEqualTo(5);
        // 开始校验实际结果 statuses.stream().filter(status -> status == 429).count()).isEqualTo(15)，后续链式断言给出期望。
        assertThat(statuses.stream().filter(status -> status == 429).count()).isEqualTo(15);
        // 核对模拟依赖的调用及次数：verify(retrieval, times(5)).searchKeywords(any(), any())。
        verify(retrieval, times(5)).searchKeywords(any(), any());
        // 向当前集合加入元素：OBSERVATIONS.add(Map.of("case", "concurrent_search_rate_limit", "requests", 20, "admitted", 5, "limited", 15))。
        OBSERVATIONS.add(Map.of("case", "concurrent_search_rate_limit", "requests", 20, "admitted", 5, "limited", 15));
    }

    // 借出连接池中的全部连接，模拟数据库连接饱和。
    private List<Connection> borrowEntirePool() throws Exception {
        // 创建held（List<Connection>），初始化参数见当前表达式。
        List<Connection> held = new ArrayList<>();
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 在 `i < pool.getMaximumPoolSize()` 成立期间重复处理当前逻辑。
            for (int i = 0; i < pool.getMaximumPoolSize(); i++) held.add(pool.getConnection());
            // 开始校验实际结果 pool.getHikariPoolMXBean().getActiveConnections()).isEqualTo(pool.getMaximumPoolSize())，后续链式断言给出期望。
            assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isEqualTo(pool.getMaximumPoolSize());
            // 返回 held，作为当前方法的处理结果。
            return held;
        // 捕获 Exception | AssertionError failure) { release(held，进入下方统一转换或资源处理逻辑。
        } catch (Exception | AssertionError failure) { release(held); throw failure; }
    }

    // 归还测试借用的连接，允许后续请求恢复。
    private void release(List<Connection> held) throws Exception {
        // 逐个处理 held 中的 数据库连接。
        for (Connection connection : held) connection.close();
        // 开始校验实际结果 pool.getHikariPoolMXBean().getActiveConnections()).isZero()，后续链式断言给出期望。
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
    }

    // 根据测试服务端口和接口路径构造 HTTP URI。
    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }
    // 执行带指定身份的 HTTP GET 请求。
    private HttpResponse<String> get(String path, String token) throws Exception {
        // 计算HTTP请求（var）：`HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(8))`。
        var request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(8));
        // 根据 令牌已提供 决定是否执行此分支。
        if (token != null) request.header("Authorization", "Bearer " + token);
        // 记录单调时钟时间到开始时间，供后续计算耗时。
        long start = System.nanoTime();
        // 计算HTTP响应（var）：`client.send(request.GET().build(), HttpResponse.BodyHandlers.ofString())`。
        var response = client.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
        // 把 `(System.nanoTime() - start) / 1_000_000d` 保存到lastElapsedMs。
        lastElapsedMs = (System.nanoTime() - start) / 1_000_000d;
        // 返回 HTTP响应，作为当前方法的处理结果。
        return response;
    }
    // 保存lastElapsedMs（double）；由构造器或依赖注入提供。
    private double lastElapsedMs;
    // 收集当前资源边界场景的连接、缓存或响应状态。
    private void observe(String name, HttpResponse<String> response) {
        // 向当前集合加入元素：OBSERVATIONS.add(Map.of("case", name, "status", response.statusCode(), "elapsedMs", lastElapsedMs))。
        OBSERVATIONS.add(Map.of("case", name, "status", response.statusCode(), "elapsedMs", lastElapsedMs));
    }

    // 在本测试类用例结束后释放共用资源。
    @AfterAll
    // 将本机测试观测写入当前场景的证据文件。
    static void writeEvidence() throws Exception {
        // 计算output（Path）：`Path.of("target/performance/http-resource-boundaries.json")`。
        Path output = Path.of("target/performance/http-resource-boundaries.json");
        // 确保输出所需目录存在。
        Files.createDirectories(output.getParent());
        // 使用 JSON 序列化器把统一响应结构写入输出流。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "scope", "Actual loopback application HTTP, MySQL and Redis; only search retrieval is mocked.",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "poolMaximum", 3, "connectionTimeoutMs", 3000, "observations", OBSERVATIONS));
    }
}
