// 声明 com.example.smartmall.performance 包，归属本机性能与资源边界测试。
package com.example.smartmall.performance;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 clearInvocations，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.clearInvocations;
// 静态引入 mockingDetails，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.mockingDetails;
// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static com.example.smartmall.performance.CorePerformanceDataset.*;

// 引入 AccessTokenIssuer，用于项目内模块类型。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入 SensitiveTextProtector，用于项目内模块类型。
import com.example.smartmall.auth.domain.SensitiveTextProtector;
// 引入 SensitiveTextPurpose，用于项目内模块类型。
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
// 引入 JdbcOrderRepository，用于项目内模块类型。
import com.example.smartmall.trade.infrastructure.JdbcOrderRepository;
// 引入 JwtTestKeys，用于项目内模块类型。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JsonNode，用于JSON 序列化与读取。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper，用于JSON 序列化与读取。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 HikariDataSource，用于当前实现所需的第三方类型。
import com.zaxxer.hikari.HikariDataSource;
// 引入 BigDecimal，用于大整数或精确小数计算。
import java.math.BigDecimal;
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
// 引入 IntStream，用于集合、空值包装或通用工具。
import java.util.stream.IntStream;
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
// 引入 MockitoSpyBean，用于Spring 框架组件与集成接口。
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
// 引入 GenericContainer，用于测试容器依赖。
import org.testcontainers.containers.GenericContainer;
// 引入 MySQLContainer，用于测试容器依赖。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Actual write HTTP/SQL/Redis; a delegating repository spy counts SKU-fact reads only. */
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
// 验证 OrderWriteHttpBaseline 的实现、边界和失败处理；下方用例给出具体场景。
class OrderWriteHttpBaselineIT {
    // 定义 ADDRESS 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final long ADDRESS = 916_200L;
    // 定义 WARMUP 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final int WARMUP = 5;
    // 定义 SAMPLES 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final int SAMPLES = 30;
    // 定义 JSON 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final ObjectMapper JSON = new ObjectMapper();
    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 通过 `.withDatabaseName("order_write_http_it").withUsername("test").withPassword("synthetic-test")` 配置或转换当前链中的结果。
            .withDatabaseName("order_write_http_it").withUsername("test").withPassword("synthetic-test");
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
    // 指定 Spring 使用此构造器注入依赖。
    @Autowired SensitiveTextProtector sensitive;
    // 使用 MockitoSpyBean 元数据，按注解参数配置当前类型、方法或字段。
    @MockitoSpyBean JdbcOrderRepository repository;
    // 初始化client（HttpClient），保存当前对象需要的状态。
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 保存令牌（String）；由构造器或依赖注入提供。
    private String token;

    // 在每个测试用例前准备独立的测试状态。
    @BeforeEach
    // 为本机性能测试准备合成数据和访问凭证。
    void dataset() {
        // 准备合成测试数据；具体参数见本行。
        CorePerformanceDataset.seed(jdbc);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'CUSTOMER'", OWNER);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("UPDATE mall_inventory SET on_hand_qty = 100000 WHERE warehouse_id = ?", WAREHOUSE);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：sys_user_address。
        // INSERT：写入测试或初始化所需的记录，详细表达式见字符串。
        jdbc.update("""
                INSERT INTO sys_user_address (id, user_id, receiver_cipher, phone_cipher, phone_hash,
                  province_code, city_code, district_code, detail_cipher, is_default)
                VALUES (?, ?, ?, ?, ?, '110000', '110100', '110105', ?, 1)
                """, ADDRESS, OWNER, sensitive.protect(SensitiveTextPurpose.ADDRESS_RECEIVER, "Synthetic buyer"),
                // 通过 `sensitive.protect(SensitiveTextPurpose.ADDRESS_PHONE, "13800138000"), new byte[32],` 完成当前依赖调用或数据转换。
                sensitive.protect(SensitiveTextPurpose.ADDRESS_PHONE, "13800138000"), new byte[32],
                // 通过 `sensitive.protect(SensitiveTextPurpose.ADDRESS_DETAIL, "Synthetic road 1"))` 完成当前依赖调用或数据转换。
                sensitive.protect(SensitiveTextPurpose.ADDRESS_DETAIL, "Synthetic road 1"));
        // 把 `tokens.issue(OWNER, "perf_synthetic", List.of("CUSTOMER")).value()` 保存到令牌。
        token = tokens.issue(OWNER, "perf_synthetic", List.of("CUSTOMER")).value();
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 使用 Timeout 元数据，按注解参数配置当前类型、方法或字段。
    @Timeout(180)
    // 测量订单预览、创建和幂等重放，并核验同键并发及已提交事实。
    void measuresPreviewCreateReplayAndChecksSameKeyConcurrencyAndCommittedFacts() throws Exception {
        // 创建results（List<Map<String, Object>>），初始化参数见当前表达式。
        List<Map<String, Object>> results = new ArrayList<>();
        // 逐个处理 `new int[]{1, 20, 100}` 中的 lines。
        for (int lines : new int[] {1, 20, 100}) {
            // 在 `i < WARMUP` 成立期间重复处理当前逻辑。
            for (int i = 0; i < WARMUP; i++) iteration(lines, "http-write-warm-" + lines + "-" + i);
            // 创建样本列表（List<WriteSample>），初始化参数见当前表达式。
            List<WriteSample> samples = new ArrayList<>();
            // 在 `i < SAMPLES` 成立期间重复处理当前逻辑。
            for (int i = 0; i < SAMPLES; i++) samples.add(iteration(lines, "http-write-sample-" + lines + "-" + i));
            // 向当前集合加入元素：results.add(summarize(lines, samples))。
            results.add(summarize(lines, samples));
        }
        // 计算concurrent（Map<String, Object>）：`concurrentSameKey()`。
        Map<String, Object> concurrent = concurrentSameKey();
        // 计算expectedOrders（int）：`(WARMUP + SAMPLES) * 3 + 1`。
        int expectedOrders = (WARMUP + SAMPLES) * 3 + 1;
        // 计算expectedLines（int）：`(WARMUP + SAMPLES) * (1 + 20 + 100) + 100`。
        int expectedLines = (WARMUP + SAMPLES) * (1 + 20 + 100) + 100;
        // 创建committed（Map<String, Object>），初始化参数见当前表达式。
        Map<String, Object> committed = new LinkedHashMap<>();
        // 向committed写入键 "orders"，对应值来自 count("SELECT COUNT(*) FROM mall_order WHERE idempotency_key LIKE 'http-wr…。
        committed.put("orders", count("SELECT COUNT(*) FROM mall_order WHERE idempotency_key LIKE 'http-write-%'"));
        // 向committed写入键 "orderLines"，对应值来自 count("SELECT COUNT(*) FROM mall_order_item WHERE order_id IN (SELECT id F…。
        committed.put("orderLines", count("SELECT COUNT(*) FROM mall_order_item WHERE order_id IN (SELECT id FROM mall_order WHERE idempotency_key LIKE 'http-write-%')"));
        // 向committed写入键 "reservationLogs"，对应值来自 count("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type = 'RESERVE'"。
        committed.put("reservationLogs", count("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type = 'RESERVE'"));
        // 向committed写入键 "reservedQuantity"，对应值来自 count("SELECT SUM(reserved_qty) FROM mall_inventory"。
        committed.put("reservedQuantity", count("SELECT SUM(reserved_qty) FROM mall_inventory"));
        // 向committed写入键 "orderOutbox"，对应值来自 count("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type = 'ORDER…。
        committed.put("orderOutbox", count("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type = 'ORDER'"));
        // 向committed写入键 "remainingCartLines"，对应值来自 count("SELECT COUNT(*) FROM mall_cart_item WHERE cart_id = " + CART。
        committed.put("remainingCartLines", count("SELECT COUNT(*) FROM mall_cart_item WHERE cart_id = " + CART));
        // 创建report（Map<String, Object>），初始化参数见当前表达式。
        Map<String, Object> report = new LinkedHashMap<>();
        // 向report写入键 "schemaVersion"，对应值来自 1。
        report.put("schemaVersion", 1);
        // 向report写入键 "generatedAt"，对应值来自 Instant.now().toString(。
        report.put("generatedAt", Instant.now().toString());
        // 向report写入键 "scope"，对应值来自 "Actual loopback POST preview/create/replay with JWT, MySQL and Redis; rep…。
        report.put("scope", "Actual loopback POST preview/create/replay with JWT, MySQL and Redis; repository spy delegates all work and counts SKU fact reads.");
        // 向report写入键 "limitations"，对应值来自 "Warm-cache local sequential observation; cart refill outside timings. Inc…。
        report.put("limitations", "Warm-cache local sequential observation; cart refill outside timings. Includes spy/validation overhead. No payment/provider/production SLA claim.");
        // 向report写入键 "dataset"，对应值来自 Map.of("products", PRODUCTS, "skus", PRODUCTS * SKUS_PER_PRODUCT,。
        report.put("dataset", Map.of("products", PRODUCTS, "skus", PRODUCTS * SKUS_PER_PRODUCT,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "existingOrders", ORDERS, "warmupPerScenario", WARMUP, "samplesPerScenario", SAMPLES));
        // 向report写入键 "scenarios"，对应值来自 results。
        report.put("scenarios", results);
        // 向report写入键 "concurrentSameKey"，对应值来自 concurrent。
        report.put("concurrentSameKey", concurrent);
        // 向report写入键 "committedFacts"，对应值来自 committed。
        report.put("committedFacts", committed);
        // 计算output（Path）：`Path.of(System.getProperty("smartmall.perf.write-output", "target/performance/order-write-http.json"))`。
        Path output = Path.of(System.getProperty("smartmall.perf.write-output", "target/performance/order-write-http.json"));
        // 确保输出所需目录存在。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 使用 JSON 序列化器把统一响应结构写入输出流。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), report);
        // 开始校验实际结果 concurrent.get("created")).isEqualTo(1L)，后续链式断言给出期望。
        assertThat(concurrent.get("created")).isEqualTo(1L);
        // 开始校验实际结果 concurrent.get("replayed")).isEqualTo(7L)，后续链式断言给出期望。
        assertThat(concurrent.get("replayed")).isEqualTo(7L);
        // 开始校验实际结果 concurrent.get("distinctOrderIds")).isEqualTo(1L)，后续链式断言给出期望。
        assertThat(concurrent.get("distinctOrderIds")).isEqualTo(1L);
        // 开始校验实际结果 committed).containsEntry("orders", expectedOrders).containsEntry("orderLines", expectedLines)，后续链式断言给出期望。
        assertThat(committed).containsEntry("orders", expectedOrders).containsEntry("orderLines", expectedLines)
                // 通过 `.containsEntry("reservationLogs", expectedLines).containsEntry("reservedQuantity", expectedLines)` 配置或转换当前链中的结果。
                .containsEntry("reservationLogs", expectedLines).containsEntry("reservedQuantity", expectedLines)
                // 通过 `.containsEntry("orderOutbox", expectedOrders).containsEntry("remainingCartLines", 0)` 配置或转换当前链中的结果。
                .containsEntry("orderOutbox", expectedOrders).containsEntry("remainingCartLines", 0);
        // 开始校验实际结果 count("SELECT COUNT(*) FROM mall_inventory WHERE reserved_qty > on_hand_qty")).isZero()，后续链式断言给出期望。
        assertThat(count("SELECT COUNT(*) FROM mall_inventory WHERE reserved_qty > on_hand_qty")).isZero();
        // 开始校验实际结果 pool.getHikariPoolMXBean().getActiveConnections()).isZero()，后续链式断言给出期望。
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
        // 验证跨批次边界时订单批量事实查询仍完整且满足 SQL 预算。
        assertBatchFactsAcrossChunkBoundary();
    }

    // 验证跨批次边界时订单批量事实查询仍完整且满足 SQL 预算。
    private void assertBatchFactsAcrossChunkBoundary() {
        // 开始校验实际结果 repository.findSkuSellableFacts(List.of())).isEmpty()，后续链式断言给出期望。
        assertThat(repository.findSkuSellableFacts(List.of())).isEmpty();
        // 创建ids（List<Long>），初始化参数见当前表达式。
        List<Long> ids = new ArrayList<>(IntStream.range(0, 501).mapToObj(i -> 2_000_000L + i).toList());
        // 向当前集合加入元素：ids.add(2_000_000L)。
        ids.add(2_000_000L);
        // 向当前集合加入元素：ids.add(999_999_999L)。
        ids.add(999_999_999L);
        // 计算facts（var）：`repository.findSkuSellableFacts(ids)`。
        var facts = repository.findSkuSellableFacts(ids);
        // 开始校验实际结果 facts).hasSize(501)，后续链式断言给出期望。
        assertThat(facts).hasSize(501);
        // 开始校验实际结果 facts).extracting(value -> value.skuId()).doesNotHaveDuplicates()，后续链式断言给出期望。
        assertThat(facts).extracting(value -> value.skuId()).doesNotHaveDuplicates();
        // 计算first（var）：`facts.stream().filter((value)->value.skuId() == 2000000L).findFirst().orElseThrow()`。
        var first = facts.stream().filter(value -> value.skuId() == 2_000_000L).findFirst().orElseThrow();
        // 开始校验实际结果 first.productId()).isEqualTo(1_000_000L)，后续链式断言给出期望。
        assertThat(first.productId()).isEqualTo(1_000_000L);
        // 开始校验实际结果 first.productNo()).isEqualTo("PERF-P-0")，后续链式断言给出期望。
        assertThat(first.productNo()).isEqualTo("PERF-P-0");
        // 开始校验实际结果 first.skuCode()).isEqualTo("PERF-S-0")，后续链式断言给出期望。
        assertThat(first.skuCode()).isEqualTo("PERF-S-0");
        // 开始校验实际结果 first.imageObjectKey()).isEqualTo("perf/0.png")，后续链式断言给出期望。
        assertThat(first.imageObjectKey()).isEqualTo("perf/0.png");
        // 开始校验实际结果 first.coverFileId()).isEqualTo(4_000_000L)，后续链式断言给出期望。
        assertThat(first.coverFileId()).isEqualTo(4_000_000L);
        // 开始校验实际结果 first.salePrice()).isEqualByComparingTo("100")，后续链式断言给出期望。
        assertThat(first.salePrice()).isEqualByComparingTo("100");
        // 开始校验实际结果 first.productOnSale()).isTrue()，后续链式断言给出期望。
        assertThat(first.productOnSale()).isTrue();
        // 开始校验实际结果 first.skuEnabled()).isTrue()，后续链式断言给出期望。
        assertThat(first.skuEnabled()).isTrue();
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        assertThat(first.availableQuantity()).isEqualTo(jdbc.queryForObject(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "SELECT SUM(available_qty) FROM mall_inventory WHERE sku_id = 2000000", Long.class));
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("UPDATE mall_warehouse SET status = 'DISABLED' WHERE id = ?", WAREHOUSE);
        // 开始校验实际结果 repository.findSkuSellableFacts(List.of(2_000_000L)).getFirst().availableQuantity()).isZero()，后续链式断言给出期望。
        assertThat(repository.findSkuSellableFacts(List.of(2_000_000L)).getFirst().availableQuantity()).isZero();
    }

    // 执行一轮订单预览、创建及幂等重放，并记录耗时。
    private WriteSample iteration(int lines, String key) throws Exception {
        // 为下一轮订单写入测试补充购物车条目。
        refillCart(lines);
        // 计算preview（var）：`post("/api/v1/checkout-previews", JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS))), null)`。
        var preview = post("/api/v1/checkout-previews", JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS))), null);
        // 开始校验实际结果 preview.status()).isEqualTo(200)，后续链式断言给出期望。
        assertThat(preview.status()).isEqualTo(200);
        // 开始校验实际结果 preview.data().path("ready").asBoolean()).isTrue()，后续链式断言给出期望。
        assertThat(preview.data().path("ready").asBoolean()).isTrue();
        // 开始校验实际结果 preview.data().path("items").size()).isEqualTo(lines)，后续链式断言给出期望。
        assertThat(preview.data().path("items").size()).isEqualTo(lines);
        // 计算expectedAmount（BigDecimal）：`BigDecimal.valueOf(IntStream.range(0, lines).map((i)->100 + i % SKUS_PER_PRODUCT).sum())`。
        BigDecimal expectedAmount = BigDecimal.valueOf(IntStream.range(0, lines).map(i -> 100 + i % SKUS_PER_PRODUCT).sum());
        // 计算HTTP请求（String）：`JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS), "previewToken", preview.data().path("prev…`。
        String request = JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS),
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "previewToken", preview.data().path("previewToken").asText()));
        // 通过 `clearInvocations(repository)` 完成当前依赖调用或数据转换。
        clearInvocations(repository);
        // 计算created（var）：`post("/api/v1/orders", request, key)`。
        var created = post("/api/v1/orders", request, key);
        // 计算factReads（int）：`(int)mockingDetails(repository).getInvocations().stream().filter((call)->call.getMethod().getName().equals("f…`。
        int factReads = (int) mockingDetails(repository).getInvocations().stream()
                // 只保留满足当前 lambda 条件的元素。
                .filter(call -> call.getMethod().getName().equals("findSkuSellableFacts")).count();
        // 开始校验实际结果 created.status()).isEqualTo(201)，后续链式断言给出期望。
        assertThat(created.status()).isEqualTo(201);
        // 开始校验实际结果 created.data().path("items").size()).isEqualTo(lines)，后续链式断言给出期望。
        assertThat(created.data().path("items").size()).isEqualTo(lines);
        // 开始校验实际结果 new BigDecimal(created.data().path("payAmount").asText())).isEqualByComparingTo(expectedAmount)，后续链式断言给出期望。
        assertThat(new BigDecimal(created.data().path("payAmount").asText())).isEqualByComparingTo(expectedAmount);
        // 计算待重放列表（var）：`post("/api/v1/orders", request, key)`。
        var replay = post("/api/v1/orders", request, key);
        // 开始校验实际结果 replay.status()).isEqualTo(200)，后续链式断言给出期望。
        assertThat(replay.status()).isEqualTo(200);
        // 开始校验实际结果 replay.replayed()).isTrue()，后续链式断言给出期望。
        assertThat(replay.replayed()).isTrue();
        // 开始校验实际结果 replay.data().path("id").asText()).isEqualTo(created.data().path("id").asText())，后续链式断言给出期望。
        assertThat(replay.data().path("id").asText()).isEqualTo(created.data().path("id").asText());
        // 创建并返回 WriteSample 结果，字段值由当前表达式给出。
        return new WriteSample(preview.elapsedMs(), created.elapsedMs(), replay.elapsedMs(), factReads);
    }

    // 并发提交相同幂等键，验证只形成一份已提交结果。
    private Map<String, Object> concurrentSameKey() throws Exception {
        // 为下一轮订单写入测试补充购物车条目。
        refillCart(100);
        // 计算preview（var）：`post("/api/v1/checkout-previews", JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS))), null)`。
        var preview = post("/api/v1/checkout-previews", JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS))), null);
        // 开始校验实际结果 preview.status()).isEqualTo(200)，后续链式断言给出期望。
        assertThat(preview.status()).isEqualTo(200);
        // 计算HTTP请求（String）：`JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS), "previewToken", preview.data().path("prev…`。
        String request = JSON.writeValueAsString(Map.of("addressId", Long.toString(ADDRESS),
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "previewToken", preview.data().path("previewToken").asText()));
        // 创建responses（List<Outcome>），初始化参数见当前表达式。
        List<Outcome> responses = new ArrayList<>();
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (var executor = Executors.newFixedThreadPool(8)) {
            // 创建开始时间（var），初始化参数见当前表达式。
            var start = new CountDownLatch(1);
            // 创建pending（List<java.util.concurrent.Future<Outcome>>），初始化参数见当前表达式。
            List<java.util.concurrent.Future<Outcome>> pending = new ArrayList<>();
            // 在 `i < 8` 成立期间重复处理当前逻辑。
            for (int i = 0; i < 8; i++) pending.add(executor.submit(() -> {
                // 通过 `start.await(); return post("/api/v1/orders", request, "http-write-concurrent")` 完成当前依赖调用或数据转换。
                start.await(); return post("/api/v1/orders", request, "http-write-concurrent");
            }));
            // 通过 `start.countDown()` 完成当前依赖调用或数据转换。
            start.countDown();
            // 逐个处理 pending 中的 HTTP响应。
            for (var response : pending) responses.add(response.get(30, TimeUnit.SECONDS));
        }
        // 返回条件判断结果：`Map.of("requests", 8, "created", responses.stream().filter((value)->value.status() == 201).count(), "replayed…`。
        return Map.of("requests", 8, "created", responses.stream().filter(value -> value.status() == 201).count(),
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "replayed", responses.stream().filter(value -> value.status() == 200 && value.replayed()).count(),
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "statuses", responses.stream().map(Outcome::status).toList(),
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "distinctOrderIds", responses.stream().filter(value -> value.status() == 200 || value.status() == 201)
                        // 将每个元素转换为 lambda 或方法引用指定的新结构。
                        .map(value -> value.data().path("id").asText()).distinct().count());
    }

    // 为下一轮订单写入测试补充购物车条目。
    private void refillCart(int lines) {
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("DELETE FROM mall_cart_item WHERE cart_id = ?", CART);
        // 通过 `jdbc.batchUpdate("INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected) VALUES (?, ?, ?, 1, 1)",` 完成当前依赖调用或数据转换。
        jdbc.batchUpdate("INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected) VALUES (?, ?, ?, 1, 1)",
                // 通过 `IntStream.range(0, lines).boxed().toList(), 100, (ps, i) -> {` 完成当前依赖调用或数据转换。
                IntStream.range(0, lines).boxed().toList(), 100, (ps, i) -> {
                    // 通过 `ps.setLong(1, 6_100_000L + i); ps.setLong(2, CART); ps.setLong(3, 2_000_000L + i)` 完成当前依赖调用或数据转换。
                    ps.setLong(1, 6_100_000L + i); ps.setLong(2, CART); ps.setLong(3, 2_000_000L + i);
                });
    }

    // 执行测试 POST 请求并解析响应，同时记录耗时与重放标记。
    private Outcome post(String path, String body, String key) throws Exception {
        // 计算HTTP请求（var）：`HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(30)).header(…`。
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                // 通过 `.timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")` 配置或转换当前链中的结果。
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
                // 通过 `.header("Authorization", "Bearer " + token)` 配置或转换当前链中的结果。
                .header("Authorization", "Bearer " + token);
        // 根据 键已提供 决定是否执行此分支。
        if (key != null) request.header("Idempotency-Key", key);
        // 记录单调时钟时间到开始时间，供后续计算耗时。
        long start = System.nanoTime();
        // 计算HTTP响应（var）：`client.send(request.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofByte…`。
        var response = client.send(request.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofByteArray());
        // 记录单调时钟时间到耗时，供后续计算耗时。
        double elapsed = (System.nanoTime() - start) / 1_000_000d;
        // 计算root（var）：`JSON.readTree(response.body())`。
        var root = JSON.readTree(response.body());
        // 根据 `response.statusCode() == 200 || response.statusCode() == 201` 决定是否执行此分支。
        if (response.statusCode() == 200 || response.statusCode() == 201) assertThat(root.path("code").asText()).isEqualTo("0");
        // 创建并返回 Outcome 结果，字段值由当前表达式给出。
        return new Outcome(response.statusCode(), root.path("data"),
                // 通过 `response.headers().firstValue("Idempotent-Replayed").orElse("").equals("true"), elapsed)` 完成当前依赖调用或数据转换。
                response.headers().firstValue("Idempotent-Replayed").orElse("").equals("true"), elapsed);
    }

    // 按当前样本汇总耗时分位数、成功数和错误数等本机观测。
    private Map<String, Object> summarize(int lines, List<WriteSample> samples) {
        // 创建结果（var），初始化参数见当前表达式。
        var result = new LinkedHashMap<String, Object>();
        // 向结果写入键 "lines"，对应值来自 lines。
        result.put("lines", lines);
        // 向结果写入键 "samples"，对应值来自 samples。
        result.put("samples", samples);
        // 向结果写入键 "preview"，对应值来自 quantiles(samples.stream().map(WriteSample::previewMs).toList(。
        result.put("preview", quantiles(samples.stream().map(WriteSample::previewMs).toList()));
        // 向结果写入键 "create"，对应值来自 quantiles(samples.stream().map(WriteSample::createMs).toList(。
        result.put("create", quantiles(samples.stream().map(WriteSample::createMs).toList()));
        // 向结果写入键 "replay"，对应值来自 quantiles(samples.stream().map(WriteSample::replayMs).toList(。
        result.put("replay", quantiles(samples.stream().map(WriteSample::replayMs).toList()));
        // 向结果写入键 "skuFactReadCalls"，对应值来自 samples.stream().map(WriteSample::skuFactReads).distinct().toList(。
        result.put("skuFactReadCalls", samples.stream().map(WriteSample::skuFactReads).distinct().toList());
        // 向当前程序标准输出报告处理结果。
        System.out.printf("write_baseline lines=%d create=%s skuReads=%s%n", lines, result.get("create"), result.get("skuFactReadCalls"));
        // 返回 结果，作为当前方法的处理结果。
        return result;
    }

    // 从排序后的耗时样本计算指定分位数。
    private Map<String, Double> quantiles(List<Double> values) {
        // 计算sorted（var）：`values.stream().sorted().toList()`。
        var sorted = values.stream().sorted().toList();
        // 返回 `Map.of("p50Ms", sorted.get((int)Math.ceil(sorted.size() * 0.5) - 1), "p95Ms", sorted.get((int)Math.ceil(sorte…`，作为当前方法的处理结果。
        return Map.of("p50Ms", sorted.get((int) Math.ceil(sorted.size() * .5) - 1),
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "p95Ms", sorted.get((int) Math.ceil(sorted.size() * .95) - 1));
    }

    // 执行当前基线测试需要的事实数量统计。
    private int count(String sql) { return jdbc.queryForObject(sql, Integer.class); }
    // 验证 OrderWriteHttpBaseline 的实现、边界和失败处理；下方用例给出具体场景。
    private record Outcome(int status, JsonNode data, boolean replayed, double elapsedMs) { }
    // 验证 OrderWriteHttpBaseline 的实现、边界和失败处理；下方用例给出具体场景。
    private record WriteSample(double previewMs, double createMs, double replayMs, int skuFactReads) { }
}
