// 声明 com.example.smartmall.performance 包，归属本机性能与资源边界测试。
package com.example.smartmall.performance;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static com.example.smartmall.performance.CorePerformanceDataset.*;

// 引入 AccessTokenIssuer，用于项目内模块类型。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入 JwtTestKeys，用于项目内模块类型。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JsonNode，用于JSON 序列化与读取。
import com.fasterxml.jackson.databind.JsonNode;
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
// 引入 Duration，用于时间表示与可替换时钟。
import java.time.Duration;
// 引入 Instant，用于时间表示与可替换时钟。
import java.time.Instant;
// 引入 ArrayList，用于集合、空值包装或通用工具。
import java.util.ArrayList;
// 引入 LinkedHashMap，用于集合、空值包装或通用工具。
import java.util.LinkedHashMap;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Map，用于集合、空值包装或通用工具。
import java.util.Map;
// 引入 CountDownLatch，用于集合、空值包装或通用工具。
import java.util.concurrent.CountDownLatch;
// 引入 Executors，用于集合、空值包装或通用工具。
import java.util.concurrent.Executors;
// 引入 TimeUnit，用于集合、空值包装或通用工具。
import java.util.concurrent.TimeUnit;
// 引入 AtomicInteger，用于集合、空值包装或通用工具。
import java.util.concurrent.atomic.AtomicInteger;
// 引入 Consumer，用于集合、空值包装或通用工具。
import java.util.function.Consumer;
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
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 DirtiesContext，用于Spring 框架组件与集成接口。
import org.springframework.test.annotation.DirtiesContext;
// 引入 DynamicPropertyRegistry，用于Spring 框架组件与集成接口。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 DynamicPropertySource，用于Spring 框架组件与集成接口。
import org.springframework.test.context.DynamicPropertySource;
// 引入 GenericContainer，用于测试容器依赖。
import org.testcontainers.containers.GenericContainer;
// 引入 MySQLContainer，用于测试容器依赖。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Socket HTTP through the actual app/security/SQL/Redis, with deterministic synthetic data. */
// 启用 Testcontainers 生命周期管理，为集成测试提供隔离依赖。
@Testcontainers
// 使用 DirtiesContext 元数据，按注解参数配置当前类型、方法或字段。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 为测试启动 Spring Boot 应用上下文，具体 Web 模式和配置以参数为准。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证 CoreHttpBaseline 的实现、边界和失败处理；下方用例给出具体场景。
class CoreHttpBaselineIT {
    // 定义 ADMIN 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final long ADMIN = 916_100L;
    // 定义 WARMUP 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final int WARMUP = 5;
    // 定义 SAMPLES 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final int SAMPLES = 30;
    // 定义 JSON 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final ObjectMapper JSON = new ObjectMapper();
    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 通过 `.withDatabaseName("core_http_baseline_it").withUsername("test").withPassword("synthetic-test")` 配置或转换当前链中的结果。
            .withDatabaseName("core_http_baseline_it").withUsername("test").withPassword("synthetic-test");
    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            // 通过 `.withExposedPorts(6379)` 配置或转换当前链中的结果。
            .withExposedPorts(6379);

    // 向测试上下文动态注入当前测试依赖的连接或配置属性。
    @DynamicPropertySource
    // 向当前集成测试注入隔离数据库、缓存等动态配置。
    static void properties(DynamicPropertyRegistry registry) {
        // 向当前集合加入元素：registry.add("spring.datasource.url", () -> MYSQL.getJdbcUrl()。
        registry.add("spring.datasource.url", () -> MYSQL.getJdbcUrl()
                // 通过 `+ (MYSQL.getJdbcUrl().contains("?") ? "&" : "?")` 完成当前依赖调用或数据转换。
                + (MYSQL.getJdbcUrl().contains("?") ? "&" : "?")
                // 继续拼接当前表达式所需的文本或数值：+ "rewriteBatchedStatements=true&connectTimeout=2000&socketTimeout=10000");。
                + "rewriteBatchedStatements=true&connectTimeout=2000&socketTimeout=10000");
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
    @Autowired AccessTokenIssuer tokens;
    // 初始化client（HttpClient），保存当前对象需要的状态。
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 保存ownerToken（String）；由构造器或依赖注入提供。
    private String ownerToken;
    // 保存adminToken（String）；由构造器或依赖注入提供。
    private String adminToken;

    // 在每个测试用例前准备独立的测试状态。
    @BeforeEach
    // 为本机性能测试准备合成数据和访问凭证。
    void dataset() {
        // 准备合成测试数据；具体参数见本行。
        CorePerformanceDataset.seed(jdbc);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'CUSTOMER'", OWNER);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, 'http_perf_admin', 'synthetic', 'Fixture', 'ACTIVE')", ADMIN);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN'", ADMIN);
        // 把 `tokens.issue(OWNER, "perf_synthetic", List.of("CUSTOMER")).value()` 保存到ownerToken。
        ownerToken = tokens.issue(OWNER, "perf_synthetic", List.of("CUSTOMER")).value();
        // 把 `tokens.issue(ADMIN, "http_perf_admin", List.of("PLATFORM_ADMIN")).value()` 保存到adminToken。
        adminToken = tokens.issue(ADMIN, "http_perf_admin", List.of("PLATFORM_ADMIN")).value();
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 使用 Timeout 元数据，按注解参数配置当前类型、方法或字段。
    @Timeout(120)
    // 记录顺序与 8 客户端并发的 HTTP 本机基线，并检查连接等资源归还。
    void recordsSequentialAndEightClientHttpBaselinesWithoutResourceLeaks() throws Exception {
        // 创建cases（var），初始化参数见当前表达式。
        var cases = List.of(
                // 通过 `new HttpCase("catalog_page_20", "/api/v1/products?size=20", null,` 完成当前依赖调用或数据转换。
                new HttpCase("catalog_page_20", "/api/v1/products?size=20", null,
                        // 开始校验实际结果 data.path("items").size()).isEqualTo(20); assertThat(data.path("total").asInt()).isEqualTo(PRODUCTS…，后续链式断言给出期望。
                        data -> { assertThat(data.path("items").size()).isEqualTo(20); assertThat(data.path("total").asInt()).isEqualTo(PRODUCTS); }),
                // 通过 `new HttpCase("product_detail_3_skus", "/api/v1/products/1000000", null,` 完成当前依赖调用或数据转换。
                new HttpCase("product_detail_3_skus", "/api/v1/products/1000000", null,
                        // 开始校验实际结果 data.path("skus").size()).isEqualTo(SKUS_PER_PRODUCT)),，后续链式断言给出期望。
                        data -> assertThat(data.path("skus").size()).isEqualTo(SKUS_PER_PRODUCT)),
                // 通过 `new HttpCase("cart_100_lines", "/api/v1/cart", ownerToken,` 完成当前依赖调用或数据转换。
                new HttpCase("cart_100_lines", "/api/v1/cart", ownerToken,
                        // 开始校验实际结果 data.path("items").size()).isEqualTo(100)),，后续链式断言给出期望。
                        data -> assertThat(data.path("items").size()).isEqualTo(100)),
                // 通过 `new HttpCase("orders_page_20", "/api/v1/orders?size=20", ownerToken,` 完成当前依赖调用或数据转换。
                new HttpCase("orders_page_20", "/api/v1/orders?size=20", ownerToken,
                        // 开始校验实际结果 data.path("items").size()).isEqualTo(20)),，后续链式断言给出期望。
                        data -> assertThat(data.path("items").size()).isEqualTo(20)),
                // 通过 `new HttpCase("dictionary_cache_hit", "/api/v1/dictionaries/PRODUCT_STATUS/items", null,` 完成当前依赖调用或数据转换。
                new HttpCase("dictionary_cache_hit", "/api/v1/dictionaries/PRODUCT_STATUS/items", null,
                        // 开始校验实际结果 data.path("items").size()).isPositive()),，后续链式断言给出期望。
                        data -> assertThat(data.path("items").size()).isPositive()),
                // 通过 `new HttpCase("admin_budget_cache_hit", "/api/v1/admin/platform/model-budget", adminToken,` 完成当前依赖调用或数据转换。
                new HttpCase("admin_budget_cache_hit", "/api/v1/admin/platform/model-budget", adminToken,
                        // 开始校验实际结果 data.has("chatLimit")).isTrue()))，后续链式断言给出期望。
                        data -> assertThat(data.has("chatLimit")).isTrue()));
        // 创建sequential（List<Map<String, Object>>），初始化参数见当前表达式。
        List<Map<String, Object>> sequential = new ArrayList<>();
        // 逐个处理 cases 中的 HTTP请求。
        for (HttpCase request : cases) {
            // 在 `i < WARMUP` 成立期间重复处理当前逻辑。
            for (int i = 0; i < WARMUP; i++) assertThat(send(request).failure()).isNull();
            // 创建样本列表（List<Sample>），初始化参数见当前表达式。
            List<Sample> samples = new ArrayList<>();
            // 在 `i < SAMPLES` 成立期间重复处理当前逻辑。
            for (int i = 0; i < SAMPLES; i++) samples.add(send(request));
            // 向当前集合加入元素：sequential.add(summarize(request.name(), samples))。
            sequential.add(summarize(request.name(), samples));
        }
        // 计算concurrent（Map<String, Object>）：`concurrent(cases.subList(0, 4))`。
        Map<String, Object> concurrent = concurrent(cases.subList(0, 4));
        // 创建report（Map<String, Object>），初始化参数见当前表达式。
        Map<String, Object> report = new LinkedHashMap<>();
        // 向report写入键 "schemaVersion"，对应值来自 1。
        report.put("schemaVersion", 1);
        // 向report写入键 "generatedAt"，对应值来自 Instant.now().toString(。
        report.put("generatedAt", Instant.now().toString());
        // 向report写入键 "boundary"，对应值来自 "Loopback TCP HTTP through embedded Tomcat, real JWT validation, MySQL and…。
        report.put("boundary", "Loopback TCP HTTP through embedded Tomcat, real JWT validation, MySQL and Redis. No mocked business path.");
        // 向report写入键 "limitations"，对应值来自 "Local warm-cache finite closed-loop run; no production SLA, open-loop thr…。
        report.put("limitations", "Local warm-cache finite closed-loop run; no production SLA, open-loop throughput or provider/search claim.");
        // 向report写入键 "dataset"，对应值来自 Map.of("products", PRODUCTS, "skus", PRODUCTS * SKUS_PER_PRODUCT,。
        report.put("dataset", Map.of("products", PRODUCTS, "skus", PRODUCTS * SKUS_PER_PRODUCT,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "cartLines", 100, "orders", ORDERS, "orderItems", ORDERS * 3));
        // 向report写入键 "runtime"，对应值来自 Map.of("java", System.getProperty("java.version"), "database", MYSQL.getDo…。
        report.put("runtime", Map.of("java", System.getProperty("java.version"), "database", MYSQL.getDockerImageName(),
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "redis", REDIS.getDockerImageName(), "poolMaximum", pool.getMaximumPoolSize(),
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "connectionTimeoutMs", pool.getConnectionTimeout(), "warmupPerCase", WARMUP));
        // 向report写入键 "sequential"，对应值来自 sequential。
        report.put("sequential", sequential);
        // 向report写入键 "concurrent"，对应值来自 concurrent。
        report.put("concurrent", concurrent);
        // 计算output（Path）：`Path.of("target/performance/core-http-baseline.json")`。
        Path output = Path.of("target/performance/core-http-baseline.json");
        // 确保输出所需目录存在。
        Files.createDirectories(output.getParent());
        // 使用 JSON 序列化器把统一响应结构写入输出流。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), report);
        // 逐个处理 sequential 中的 结果。
        for (var result : sequential) assertThat(result.get("failures")).as(result.get("name").toString()).isEqualTo(0);
        // 开始校验实际结果 concurrent.get("failures")).isEqualTo(0)，后续链式断言给出期望。
        assertThat(concurrent.get("failures")).isEqualTo(0);
        // 等待数据库连接归还，并检查连接池恢复空闲。
        awaitIdlePool();
    }

    // 并发执行同组 HTTP 场景，并收集每个请求的观测样本。
    private Map<String, Object> concurrent(List<HttpCase> cases) throws Exception {
        // 计算concurrency（int）：8。
        int concurrency = 8;
        // 计算requests（int）：160。
        int requests = 160;
        // 创建peakActive（var），初始化参数见当前表达式。
        var peakActive = new AtomicInteger();
        // 创建peakWaiting（var），初始化参数见当前表达式。
        var peakWaiting = new AtomicInteger();
        // 计算sampler（var）：`Executors.newSingleThreadScheduledExecutor()`。
        var sampler = Executors.newSingleThreadScheduledExecutor();
        // 计算sampling（var）：`sampler.scheduleAtFixedRate(()->{ peakActive.accumulateAndGet(pool.getHikariPoolMXBean().getActiveConnections…`。
        var sampling = sampler.scheduleAtFixedRate(() -> {
            // 传入方法引用 peakActive.accumulateAndGet(pool.getHikariPoolMXBean().getActiveConnections(), Math::max)，供当前回调或流操作调用。
            peakActive.accumulateAndGet(pool.getHikariPoolMXBean().getActiveConnections(), Math::max);
            // 传入方法引用 peakWaiting.accumulateAndGet(pool.getHikariPoolMXBean().getThreadsAwaitingConnection(), Math::max)，供当前回调或流操作调用。
            peakWaiting.accumulateAndGet(pool.getHikariPoolMXBean().getThreadsAwaitingConnection(), Math::max);
        // 将 `}, 0, 2, TimeUnit.MILLISECONDS)` 作为当前调用的后续参数传入。
        }, 0, 2, TimeUnit.MILLISECONDS);
        // 创建样本列表（List<Sample>），初始化参数见当前表达式。
        List<Sample> samples = new ArrayList<>();
        // 声明startNanos（long），稍后根据实际执行结果赋值。
        long startNanos;
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (var executor = Executors.newFixedThreadPool(concurrency)) {
            // 创建开始时间（var），初始化参数见当前表达式。
            var start = new CountDownLatch(1);
            // 创建pending（List<java.util.concurrent.Future<Sample>>），初始化参数见当前表达式。
            List<java.util.concurrent.Future<Sample>> pending = new ArrayList<>();
            // 在 `i < requests` 成立期间重复处理当前逻辑。
            for (int i = 0; i < requests; i++) {
                // 计算HTTP请求（HttpCase）：`cases.get(i % cases.size())`。
                HttpCase request = cases.get(i % cases.size());
                // 向当前集合加入元素：pending.add(executor.submit(() -> { start.await(); return send(request); }))。
                pending.add(executor.submit(() -> { start.await(); return send(request); }));
            }
            // 把 `System.nanoTime()` 保存到startNanos。
            startNanos = System.nanoTime();
            // 通过 `start.countDown()` 完成当前依赖调用或数据转换。
            start.countDown();
            // 逐个处理 pending 中的 pendingRequest。
            for (var pendingRequest : pending) samples.add(pendingRequest.get(30, TimeUnit.SECONDS));
        // 无论正常返回还是抛出异常，都执行此处的资源或线程上下文清理。
        } finally {
            // 通过 `sampling.cancel(false)` 完成当前依赖调用或数据转换。
            sampling.cancel(false);
            // 通过 `sampler.shutdownNow()` 完成当前依赖调用或数据转换。
            sampler.shutdownNow();
        }
        // 记录单调时钟时间到elapsedSeconds，供后续计算耗时。
        double elapsedSeconds = (System.nanoTime() - startNanos) / 1_000_000_000d;
        // 计算结果（Map<String, Object>）：`summarize("mixed_catalog_detail_cart_orders", samples)`。
        Map<String, Object> result = summarize("mixed_catalog_detail_cart_orders", samples);
        // 向结果写入键 "concurrency"，对应值来自 concurrency。
        result.put("concurrency", concurrency);
        // 向结果写入键 "elapsedSeconds"，对应值来自 elapsedSeconds。
        result.put("elapsedSeconds", elapsedSeconds);
        // 向结果写入键 "completedRequestsPerSecond"，对应值来自 samples.size() / elapsedSeconds。
        result.put("completedRequestsPerSecond", samples.size() / elapsedSeconds);
        // 向结果写入键 "peakActiveConnections"，对应值来自 peakActive.get(。
        result.put("peakActiveConnections", peakActive.get());
        // 向结果写入键 "peakWaitingForConnection"，对应值来自 peakWaiting.get(。
        result.put("peakWaitingForConnection", peakWaiting.get());
        // 开始校验实际结果 peakActive.get()).isBetween(1, pool.getMaximumPoolSize())，后续链式断言给出期望。
        assertThat(peakActive.get()).isBetween(1, pool.getMaximumPoolSize());
        // 等待数据库连接归还，并检查连接池恢复空闲。
        awaitIdlePool();
        // 返回 结果，作为当前方法的处理结果。
        return result;
    }

    // 执行一次测试 HTTP 请求，记录状态、耗时及响应体大小。
    private Sample send(HttpCase request) {
        // 记录单调时钟时间到开始时间，供后续计算耗时。
        long start = System.nanoTime();
        // 计算状态（int）：0。
        int status = 0;
        // 计算字节内容（int）：0。
        int bytes = 0;
        // 计算failure（String）：空值。
        String failure = null;
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算builder（var）：`HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + request.path())).timeout(Duration.ofSeconds(10…`。
            var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + request.path()))
                    // 通过 `.timeout(Duration.ofSeconds(10))` 配置或转换当前链中的结果。
                    .timeout(Duration.ofSeconds(10));
            // 根据 request.token()已提供 决定是否执行此分支。
            if (request.token() != null) builder.header("Authorization", "Bearer " + request.token());
            // 计算HTTP响应（var）：`client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofByteArray())`。
            var response = client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            // 把 `response.statusCode()` 保存到状态。
            status = response.statusCode();
            // 把 `response.body().length` 保存到字节内容。
            bytes = response.body().length;
            // 开始校验实际结果 status).isEqualTo(200)，后续链式断言给出期望。
            assertThat(status).isEqualTo(200);
            // 计算root（var）：`JSON.readTree(response.body())`。
            var root = JSON.readTree(response.body());
            // 开始校验实际结果 root.path("code").asText()).isEqualTo("0")，后续链式断言给出期望。
            assertThat(root.path("code").asText()).isEqualTo("0");
            // 校验配置或输入；具体参数见本行。
            request.validate().accept(root.path("data"));
        // 捕获 Exception | AssertionError error，进入下方统一转换或资源处理逻辑。
        } catch (Exception | AssertionError error) {
            // 把 `error.getClass().getSimpleName()` 保存到failure。
            failure = error.getClass().getSimpleName();
        }
        // 创建并返回 Sample 结果，字段值由当前表达式给出。
        return new Sample(request.name(), status, (System.nanoTime() - start) / 1_000_000d, bytes, failure);
    }

    // 按当前样本汇总耗时分位数、成功数和错误数等本机观测。
    private Map<String, Object> summarize(String name, List<Sample> samples) {
        // 计算sorted（var）：`samples.stream().map(Sample::elapsedMs).sorted().toList()`。
        var sorted = samples.stream().map(Sample::elapsedMs).sorted().toList();
        // 计算failures（int）：`(int)samples.stream().filter((sample)->sample.failure() != null).count()`。
        int failures = (int) samples.stream().filter(sample -> sample.failure() != null).count();
        // 创建结果（Map<String, Object>），初始化参数见当前表达式。
        Map<String, Object> result = new LinkedHashMap<>();
        // 向结果写入键 "name"，对应值来自 name。
        result.put("name", name);
        // 向结果写入键 "requests"，对应值来自 samples.size(。
        result.put("requests", samples.size());
        // 向结果写入键 "failures"，对应值来自 failures。
        result.put("failures", failures);
        // 向结果写入键 "errorRate"，对应值来自 failures / (double) samples.size(。
        result.put("errorRate", failures / (double) samples.size());
        // 向结果写入键 "p50Ms"，对应值来自 sorted.get((int) Math.ceil(sorted.size() * .5) - 1。
        result.put("p50Ms", sorted.get((int) Math.ceil(sorted.size() * .5) - 1));
        // 向结果写入键 "p95Ms"，对应值来自 sorted.get((int) Math.ceil(sorted.size() * .95) - 1。
        result.put("p95Ms", sorted.get((int) Math.ceil(sorted.size() * .95) - 1));
        // 向结果写入键 "samples"，对应值来自 samples。
        result.put("samples", samples);
        // 向当前程序标准输出报告处理结果。
        System.out.printf("http_baseline case=%s requests=%d p50Ms=%.3f p95Ms=%.3f failures=%d%n",
                // 读取每页条数，用于当前调用的参数或返回值。
                name, samples.size(), result.get("p50Ms"), result.get("p95Ms"), failures);
        // 返回 结果，作为当前方法的处理结果。
        return result;
    }

    // 等待数据库连接归还，并检查连接池恢复空闲。
    private void awaitIdlePool() throws InterruptedException {
        // 记录单调时钟时间到deadline，供后续计算耗时。
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        // 在 `(pool.getHikariPoolMXBean().getActiveConnections() != 0 && System.nanoTime() < deadline)` 成立期间重复处理当前逻辑。
        while (pool.getHikariPoolMXBean().getActiveConnections() != 0 && System.nanoTime() < deadline) Thread.sleep(10);
        // 开始校验实际结果 pool.getHikariPoolMXBean().getActiveConnections()).isZero()，后续链式断言给出期望。
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
        // 开始校验实际结果 pool.getHikariPoolMXBean().getThreadsAwaitingConnection()).isZero()，后续链式断言给出期望。
        assertThat(pool.getHikariPoolMXBean().getThreadsAwaitingConnection()).isZero();
    }

    // 验证 CoreHttpBaseline 的实现、边界和失败处理；下方用例给出具体场景。
    private record HttpCase(String name, String path, String token, Consumer<JsonNode> validate) { }
    // 验证 CoreHttpBaseline 的实现、边界和失败处理；下方用例给出具体场景。
    private record Sample(String endpoint, int status, double elapsedMs, int responseBytes, String failure) { }
}
