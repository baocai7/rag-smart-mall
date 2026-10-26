package com.example.smartmall.performance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mockingDetails;
import static com.example.smartmall.performance.CorePerformanceDataset.*;

import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.auth.domain.SensitiveTextProtector;
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
import com.example.smartmall.trade.infrastructure.JdbcOrderRepository;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import java.math.BigDecimal;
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
import java.util.stream.IntStream;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Actual write HTTP/SQL/Redis; a delegating repository spy counts SKU-fact reads only. */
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
class OrderWriteHttpBaselineIT {
    private static final long ADDRESS = 916_200L;
    private static final int WARMUP = 5;
    private static final int SAMPLES = 30;
    private static final ObjectMapper JSON = new ObjectMapper();
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("order_write_http_it").withUsername("test").withPassword("synthetic-test");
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
    @Autowired SensitiveTextProtector sensitive;
    @MockitoSpyBean JdbcOrderRepository repository;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private String token;

    @BeforeEach
    void dataset() {
        CorePerformanceDataset.seed(jdbc);
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'CUSTOMER'", OWNER);
        jdbc.update("UPDATE mall_inventory SET on_hand_qty = 100000 WHERE warehouse_id = ?", WAREHOUSE);
        jdbc.update("""
                INSERT INTO sys_user_address (id, user_id, receiver_cipher, phone_cipher, phone_hash,
                  province_code, city_code, district_code, detail_cipher, is_default)
                VALUES (?, ?, ?, ?, ?, '110000', '110100', '110105', ?, 1)
                """, ADDRESS, OWNER, sensitive.protect(SensitiveTextPurpose.ADDRESS_RECEIVER, "Synthetic buyer"),
                sensitive.protect(SensitiveTextPurpose.ADDRESS_PHONE, "13800138000"), new byte[32],
                sensitive.protect(SensitiveTextPurpose.ADDRESS_DETAIL, "Synthetic road 1"));
        token = tokens.issue(OWNER, "perf_synthetic", List.of("CUSTOMER")).value();
    }

    @Test
    @Timeout(180)
    void measuresPreviewCreateReplayAndChecksSameKeyConcurrencyAndCommittedFacts() throws Exception {
        List<Map<String, Object>> results = new ArrayList<>();
        for (int lines : new int[] {1, 20, 100}) {
            for (int i = 0; i < WARMUP; i++) iteration(lines, "http-write-warm-" + lines + "-" + i);
            List<WriteSample> samples = new ArrayList<>();
            for (int i = 0; i < SAMPLES; i++) samples.add(iteration(lines, "http-write-sample-" + lines + "-" + i));
            results.add(summarize(lines, samples));
        }
        Map<String, Object> concurrent = concurrentSameKey();
        int expectedOrders = (WARMUP + SAMPLES) * 3 + 1;
        int expectedLines = (WARMUP + SAMPLES) * (1 + 20 + 100) + 100;
        Map<String, Object> committed = new LinkedHashMap<>();
        committed.put("orders", count("SELECT COUNT(*) FROM mall_order WHERE idempotency_key LIKE 'http-write-%'"));
        committed.put("orderLines", count("SELECT COUNT(*) FROM mall_order_item WHERE order_id IN (SELECT id FROM mall_order WHERE idempotency_key LIKE 'http-write-%')"));
        committed.put("reservationLogs", count("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type = 'RESERVE'"));
        committed.put("reservedQuantity", count("SELECT SUM(reserved_qty) FROM mall_inventory"));
        committed.put("orderOutbox", count("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type = 'ORDER'"));
        committed.put("remainingCartLines", count("SELECT COUNT(*) FROM mall_cart_item WHERE cart_id = " + CART));
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("schemaVersion", 1);
        report.put("generatedAt", Instant.now().toString());
        report.put("scope", "Actual loopback POST preview/create/replay with JWT, MySQL and Redis; repository spy delegates all work and counts SKU fact reads.");
        report.put("limitations", "Warm-cache local sequential observation; cart refill outside timings. Includes spy/validation overhead. No payment/provider/production SLA claim.");
        report.put("dataset", Map.of("products", PRODUCTS, "skus", PRODUCTS * SKUS_PER_PRODUCT,
                "existingOrders", ORDERS, "warmupPerScenario", WARMUP, "samplesPerScenario", SAMPLES));
        report.put("scenarios", results);
        report.put("concurrentSameKey", concurrent);
        report.put("committedFacts", committed);
        Path output = Path.of(System.getProperty("smartmall.perf.write-output", "target/performance/order-write-http.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), report);
        assertThat(concurrent.get("created")).isEqualTo(1L);
        assertThat(concurrent.get("replayed")).isEqualTo(7L);
        assertThat(concurrent.get("distinctOrderIds")).isEqualTo(1L);
        assertThat(committed).containsEntry("orders", expectedOrders).containsEntry("orderLines", expectedLines)
                .containsEntry("reservationLogs", expectedLines).containsEntry("reservedQuantity", expectedLines)
                .containsEntry("orderOutbox", expectedOrders).containsEntry("remainingCartLines", 0);
        assertThat(count("SELECT COUNT(*) FROM mall_inventory WHERE reserved_qty > on_hand_qty")).isZero();
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
        assertBatchFactsAcrossChunkBoundary();
    }

    private void assertBatchFactsAcrossChunkBoundary() {
        assertThat(repository.findSkuSellableFacts(List.of())).isEmpty();
        List<Long> ids = new ArrayList<>(IntStream.range(0, 501).mapToObj(i -> 2_000_000L + i).toList());
        ids.add(2_000_000L);
        ids.add(999_999_999L);
        var facts = repository.findSkuSellableFacts(ids);
        assertThat(facts).hasSize(501);
        assertThat(facts).extracting(value -> value.skuId()).doesNotHaveDuplicates();
        var first = facts.stream().filter(value -> value.skuId() == 2_000_000L).findFirst().orElseThrow();
        assertThat(first.productId()).isEqualTo(1_000_000L);
        assertThat(first.productNo()).isEqualTo("PERF-P-0");
        assertThat(first.skuCode()).isEqualTo("PERF-S-0");
        assertThat(first.imageObjectKey()).isEqualTo("perf/0.png");
        assertThat(first.coverFileId()).isEqualTo(4_000_000L);
        assertThat(first.salePrice()).isEqualByComparingTo("100");
        assertThat(first.productOnSale()).isTrue();
        assertThat(first.skuEnabled()).isTrue();
        assertThat(first.availableQuantity()).isEqualTo(jdbc.queryForObject(
                "SELECT SUM(available_qty) FROM mall_inventory WHERE sku_id = 2000000", Long.class));
        jdbc.update("UPDATE mall_warehouse SET status = 'DISABLED' WHERE id = ?", WAREHOUSE);
        assertThat(repository.findSkuSellableFacts(List.of(2_000_000L)).getFirst().availableQuantity()).isZero();
    }

    private WriteSample iteration(int lines, String key) throws Exception {
        refillCart(lines);
        var preview = post("/api/v1/checkout-previews", JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS))), null);
        assertThat(preview.status()).isEqualTo(200);
        assertThat(preview.data().path("ready").asBoolean()).isTrue();
        assertThat(preview.data().path("items").size()).isEqualTo(lines);
        BigDecimal expectedAmount = BigDecimal.valueOf(IntStream.range(0, lines).map(i -> 100 + i % SKUS_PER_PRODUCT).sum());
        String request = JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS),
                "previewToken", preview.data().path("previewToken").asText()));
        clearInvocations(repository);
        var created = post("/api/v1/orders", request, key);
        int factReads = (int) mockingDetails(repository).getInvocations().stream()
                .filter(call -> call.getMethod().getName().equals("findSkuSellableFacts")).count();
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.data().path("items").size()).isEqualTo(lines);
        assertThat(new BigDecimal(created.data().path("payAmount").asText())).isEqualByComparingTo(expectedAmount);
        var replay = post("/api/v1/orders", request, key);
        assertThat(replay.status()).isEqualTo(200);
        assertThat(replay.replayed()).isTrue();
        assertThat(replay.data().path("id").asText()).isEqualTo(created.data().path("id").asText());
        return new WriteSample(preview.elapsedMs(), created.elapsedMs(), replay.elapsedMs(), factReads);
    }

    private Map<String, Object> concurrentSameKey() throws Exception {
        refillCart(100);
        var preview = post("/api/v1/checkout-previews", JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS))), null);
        assertThat(preview.status()).isEqualTo(200);
        String request = JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS),
                "previewToken", preview.data().path("previewToken").asText()));
        List<Outcome> responses = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(8)) {
            var start = new CountDownLatch(1);
            List<java.util.concurrent.Future<Outcome>> pending = new ArrayList<>();
            for (int i = 0; i < 8; i++) pending.add(executor.submit(() -> {
                start.await(); return post("/api/v1/orders", request, "http-write-concurrent");
            }));
            start.countDown();
            for (var response : pending) responses.add(response.get(30, TimeUnit.SECONDS));
        }
        return Map.of("requests", 8, "created", responses.stream().filter(value -> value.status() == 201).count(),
                "replayed", responses.stream().filter(value -> value.status() == 200 && value.replayed()).count(),
                "statuses", responses.stream().map(Outcome::status).toList(),
                "distinctOrderIds", responses.stream().filter(value -> value.status() == 200 || value.status() == 201)
                        .map(value -> value.data().path("id").asText()).distinct().count());
    }

    private void refillCart(int lines) {
        jdbc.update("DELETE FROM mall_cart_item WHERE cart_id = ?", CART);
        jdbc.batchUpdate("INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected) VALUES (?, ?, ?, 1, 1)",
                IntStream.range(0, lines).boxed().toList(), 100, (ps, i) -> {
                    ps.setLong(1, 6_100_000L + i); ps.setLong(2, CART); ps.setLong(3, 2_000_000L + i);
                });
    }

    private Outcome post(String path, String body, String key) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + token);
        if (key != null) request.header("Idempotency-Key", key);
        long start = System.nanoTime();
        var response = client.send(request.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofByteArray());
        double elapsed = (System.nanoTime() - start) / 1_000_000d;
        var root = JSON.readTree(response.body());
        if (response.statusCode() == 200 || response.statusCode() == 201) assertThat(root.path("code").asText()).isEqualTo("0");
        return new Outcome(response.statusCode(), root.path("data"),
                response.headers().firstValue("Idempotent-Replayed").orElse("").equals("true"), elapsed);
    }

    private Map<String, Object> summarize(int lines, List<WriteSample> samples) {
        var result = new LinkedHashMap<String, Object>();
        result.put("lines", lines);
        result.put("samples", samples);
        result.put("preview", quantiles(samples.stream().map(WriteSample::previewMs).toList()));
        result.put("create", quantiles(samples.stream().map(WriteSample::createMs).toList()));
        result.put("replay", quantiles(samples.stream().map(WriteSample::replayMs).toList()));
        result.put("skuFactReadCalls", samples.stream().map(WriteSample::skuFactReads).distinct().toList());
        System.out.printf("write_baseline lines=%d create=%s skuReads=%s%n", lines, result.get("create"), result.get("skuFactReadCalls"));
        return result;
    }

    private Map<String, Double> quantiles(List<Double> values) {
        var sorted = values.stream().sorted().toList();
        return Map.of("p50Ms", sorted.get((int) Math.ceil(sorted.size() * .5) - 1),
                "p95Ms", sorted.get((int) Math.ceil(sorted.size() * .95) - 1));
    }

    private int count(String sql) { return jdbc.queryForObject(sql, Integer.class); }
    private record Outcome(int status, JsonNode data, boolean replayed, double elapsedMs) { }
    private record WriteSample(double previewMs, double createMs, double replayMs, int skuFactReads) { }
}
