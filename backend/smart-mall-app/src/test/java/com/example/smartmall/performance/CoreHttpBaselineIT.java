package com.example.smartmall.performance;

import static org.assertj.core.api.Assertions.assertThat;
import static com.example.smartmall.performance.CorePerformanceDataset.*;

import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Socket HTTP through the actual app/security/SQL/Redis, with deterministic synthetic data. */
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class CoreHttpBaselineIT {
    private static final long ADMIN = 916_100L;
    private static final int WARMUP = 5;
    private static final int SAMPLES = 30;
    private static final ObjectMapper JSON = new ObjectMapper();
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("core_http_baseline_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> MYSQL.getJdbcUrl()
                + (MYSQL.getJdbcUrl().contains("?") ? "&" : "?")
                + "rewriteBatchedStatements=true&connectTimeout=2000&socketTimeout=10000");
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired HikariDataSource pool;
    @Autowired AccessTokenIssuer tokens;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private String ownerToken;
    private String adminToken;

    @BeforeEach
    void dataset() {
        CorePerformanceDataset.seed(jdbc);
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'CUSTOMER'", OWNER);
        jdbc.update("INSERT INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, 'http_perf_admin', 'synthetic', 'Fixture', 'ACTIVE')", ADMIN);
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN'", ADMIN);
        ownerToken = tokens.issue(OWNER, "perf_synthetic", List.of("CUSTOMER")).value();
        adminToken = tokens.issue(ADMIN, "http_perf_admin", List.of("PLATFORM_ADMIN")).value();
    }

    @Test
    @Timeout(120)
    void recordsSequentialAndEightClientHttpBaselinesWithoutResourceLeaks() throws Exception {
        var cases = List.of(
                new HttpCase("catalog_page_20", "/api/v1/products?size=20", null,
                        data -> { assertThat(data.path("items").size()).isEqualTo(20); assertThat(data.path("total").asInt()).isEqualTo(PRODUCTS); }),
                new HttpCase("product_detail_3_skus", "/api/v1/products/1000000", null,
                        data -> assertThat(data.path("skus").size()).isEqualTo(SKUS_PER_PRODUCT)),
                new HttpCase("cart_100_lines", "/api/v1/cart", ownerToken,
                        data -> assertThat(data.path("items").size()).isEqualTo(100)),
                new HttpCase("orders_page_20", "/api/v1/orders?size=20", ownerToken,
                        data -> assertThat(data.path("items").size()).isEqualTo(20)),
                new HttpCase("dictionary_cache_hit", "/api/v1/dictionaries/PRODUCT_STATUS/items", null,
                        data -> assertThat(data.path("items").size()).isPositive()),
                new HttpCase("admin_budget_cache_hit", "/api/v1/admin/platform/model-budget", adminToken,
                        data -> assertThat(data.has("chatLimit")).isTrue()));
        List<Map<String, Object>> sequential = new ArrayList<>();
        for (HttpCase request : cases) {
            for (int i = 0; i < WARMUP; i++) assertThat(send(request).failure()).isNull();
            List<Sample> samples = new ArrayList<>();
            for (int i = 0; i < SAMPLES; i++) samples.add(send(request));
            sequential.add(summarize(request.name(), samples));
        }
        Map<String, Object> concurrent = concurrent(cases.subList(0, 4));
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("schemaVersion", 1);
        report.put("generatedAt", Instant.now().toString());
        report.put("boundary", "Loopback TCP HTTP through embedded Tomcat, real JWT validation, MySQL and Redis. No mocked business path.");
        report.put("limitations", "Local warm-cache finite closed-loop run; no production SLA, open-loop throughput or provider/search claim.");
        report.put("dataset", Map.of("products", PRODUCTS, "skus", PRODUCTS * SKUS_PER_PRODUCT,
                "cartLines", 100, "orders", ORDERS, "orderItems", ORDERS * 3));
        report.put("runtime", Map.of("java", System.getProperty("java.version"), "database", MYSQL.getDockerImageName(),
                "redis", REDIS.getDockerImageName(), "poolMaximum", pool.getMaximumPoolSize(),
                "connectionTimeoutMs", pool.getConnectionTimeout(), "warmupPerCase", WARMUP));
        report.put("sequential", sequential);
        report.put("concurrent", concurrent);
        Path output = Path.of("target/performance/core-http-baseline.json");
        Files.createDirectories(output.getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), report);
        for (var result : sequential) assertThat(result.get("failures")).as(result.get("name").toString()).isEqualTo(0);
        assertThat(concurrent.get("failures")).isEqualTo(0);
        awaitIdlePool();
    }

    private Map<String, Object> concurrent(List<HttpCase> cases) throws Exception {
        int concurrency = 8;
        int requests = 160;
        var peakActive = new AtomicInteger();
        var peakWaiting = new AtomicInteger();
        var sampler = Executors.newSingleThreadScheduledExecutor();
        var sampling = sampler.scheduleAtFixedRate(() -> {
            peakActive.accumulateAndGet(pool.getHikariPoolMXBean().getActiveConnections(), Math::max);
            peakWaiting.accumulateAndGet(pool.getHikariPoolMXBean().getThreadsAwaitingConnection(), Math::max);
        }, 0, 2, TimeUnit.MILLISECONDS);
        List<Sample> samples = new ArrayList<>();
        long startNanos;
        try (var executor = Executors.newFixedThreadPool(concurrency)) {
            var start = new CountDownLatch(1);
            List<java.util.concurrent.Future<Sample>> pending = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                HttpCase request = cases.get(i % cases.size());
                pending.add(executor.submit(() -> { start.await(); return send(request); }));
            }
            startNanos = System.nanoTime();
            start.countDown();
            for (var pendingRequest : pending) samples.add(pendingRequest.get(30, TimeUnit.SECONDS));
        } finally {
            sampling.cancel(false);
            sampler.shutdownNow();
        }
        double elapsedSeconds = (System.nanoTime() - startNanos) / 1_000_000_000d;
        Map<String, Object> result = summarize("mixed_catalog_detail_cart_orders", samples);
        result.put("concurrency", concurrency);
        result.put("elapsedSeconds", elapsedSeconds);
        result.put("completedRequestsPerSecond", samples.size() / elapsedSeconds);
        result.put("peakActiveConnections", peakActive.get());
        result.put("peakWaitingForConnection", peakWaiting.get());
        assertThat(peakActive.get()).isBetween(1, pool.getMaximumPoolSize());
        awaitIdlePool();
        return result;
    }

    private Sample send(HttpCase request) {
        long start = System.nanoTime();
        int status = 0;
        int bytes = 0;
        String failure = null;
        try {
            var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + request.path()))
                    .timeout(Duration.ofSeconds(10));
            if (request.token() != null) builder.header("Authorization", "Bearer " + request.token());
            var response = client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            status = response.statusCode();
            bytes = response.body().length;
            assertThat(status).isEqualTo(200);
            var root = JSON.readTree(response.body());
            assertThat(root.path("code").asText()).isEqualTo("0");
            request.validate().accept(root.path("data"));
        } catch (Exception | AssertionError error) {
            failure = error.getClass().getSimpleName();
        }
        return new Sample(request.name(), status, (System.nanoTime() - start) / 1_000_000d, bytes, failure);
    }

    private Map<String, Object> summarize(String name, List<Sample> samples) {
        var sorted = samples.stream().map(Sample::elapsedMs).sorted().toList();
        int failures = (int) samples.stream().filter(sample -> sample.failure() != null).count();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", name);
        result.put("requests", samples.size());
        result.put("failures", failures);
        result.put("errorRate", failures / (double) samples.size());
        result.put("p50Ms", sorted.get((int) Math.ceil(sorted.size() * .5) - 1));
        result.put("p95Ms", sorted.get((int) Math.ceil(sorted.size() * .95) - 1));
        result.put("samples", samples);
        System.out.printf("http_baseline case=%s requests=%d p50Ms=%.3f p95Ms=%.3f failures=%d%n",
                name, samples.size(), result.get("p50Ms"), result.get("p95Ms"), failures);
        return result;
    }

    private void awaitIdlePool() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (pool.getHikariPoolMXBean().getActiveConnections() != 0 && System.nanoTime() < deadline) Thread.sleep(10);
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
        assertThat(pool.getHikariPoolMXBean().getThreadsAwaitingConnection()).isZero();
    }

    private record HttpCase(String name, String path, String token, Consumer<JsonNode> validate) { }
    private record Sample(String endpoint, int status, double elapsedMs, int responseBytes, String failure) { }
}
