// 声明 com.example.smartmall.performance 包，归属本机性能与资源边界测试。
package com.example.smartmall.performance;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static com.example.smartmall.performance.CorePerformanceDataset.*;

// 引入 PublicProductQuery，用于项目内模块类型。
import com.example.smartmall.catalog.domain.PublicProductQuery;
// 引入 JdbcPublicProductRepository，用于项目内模块类型。
import com.example.smartmall.catalog.infrastructure.JdbcPublicProductRepository;
// 引入 JdbcCartRepository，用于项目内模块类型。
import com.example.smartmall.trade.infrastructure.JdbcCartRepository;
// 引入 JdbcOrderRepository，用于项目内模块类型。
import com.example.smartmall.trade.infrastructure.JdbcOrderRepository;
// 引入 ObjectMapper，用于JSON 序列化与读取。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 HikariConfig，用于当前实现所需的第三方类型。
import com.zaxxer.hikari.HikariConfig;
// 引入 HikariDataSource，用于当前实现所需的第三方类型。
import com.zaxxer.hikari.HikariDataSource;
// 引入 InvocationTargetException，用于反射访问与代理调用。
import java.lang.reflect.InvocationTargetException;
// 引入 Method，用于反射访问与代理调用。
import java.lang.reflect.Method;
// 引入 Proxy，用于反射访问与代理调用。
import java.lang.reflect.Proxy;
// 引入 Files，用于字节编码与文件路径处理。
import java.nio.file.Files;
// 引入 Path，用于字节编码与文件路径处理。
import java.nio.file.Path;
// 引入 Connection，用于JDBC 数据库接口。
import java.sql.Connection;
// 引入 PreparedStatement，用于JDBC 数据库接口。
import java.sql.PreparedStatement;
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
// 引入 TreeMap，用于集合、空值包装或通用工具。
import java.util.TreeMap;
// 引入 IntSupplier，用于集合、空值包装或通用工具。
import java.util.function.IntSupplier;
// 引入 IntStream，用于集合、空值包装或通用工具。
import java.util.stream.IntStream;
// 引入 Flyway，用于当前实现所需的第三方类型。
import org.flywaydb.core.Flyway;
// 引入 AfterAll，用于JUnit 测试生命周期。
import org.junit.jupiter.api.AfterAll;
// 引入 BeforeAll，用于JUnit 测试生命周期。
import org.junit.jupiter.api.BeforeAll;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 AbstractDataSource，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.datasource.AbstractDataSource;
// 引入 MySQLContainer，用于测试容器依赖。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Repository/JDBC baseline, not an HTTP load test or a production latency acceptance gate. */
// 启用 Testcontainers 生命周期管理，为集成测试提供隔离依赖。
@Testcontainers
// 验证 CoreReadPathBaseline 的实现、边界和失败处理；下方用例给出具体场景。
class CoreReadPathBaselineIT {
    // 定义 WARMUP 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final int WARMUP = 5;
    // 定义 SAMPLES 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final int SAMPLES = 30;
    // 定义 JSON 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final ObjectMapper JSON = new ObjectMapper();

    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container
    // 传入 `static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")`，用于当前表达式的数据或参数组合。
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 通过 `.withDatabaseName("core_read_baseline_it").withUsername("test").withPassword("synthetic-test")` 配置或转换当前链中的结果。
            .withDatabaseName("core_read_baseline_it").withUsername("test").withPassword("synthetic-test")
            // 通过 `.withCommand("--log-bin-trust-function-creators=1")` 配置或转换当前链中的结果。
            .withCommand("--log-bin-trust-function-creators=1");

    // 保存连接池（HikariDataSource）；由构造器或依赖注入提供。
    private static HikariDataSource pool;
    // 保存recording（RecordingDataSource）；由构造器或依赖注入提供。
    private static RecordingDataSource recording;
    // 保存数据库查询模板（JdbcTemplate）；由构造器或依赖注入提供。
    private static JdbcTemplate jdbc;
    // 保存products（JdbcPublicProductRepository）；由构造器或依赖注入提供。
    private static JdbcPublicProductRepository products;
    // 保存carts（JdbcCartRepository）；由构造器或依赖注入提供。
    private static JdbcCartRepository carts;
    // 保存orders（JdbcOrderRepository）；由构造器或依赖注入提供。
    private static JdbcOrderRepository orders;
    // 保存indexMigrationMs（long）；由构造器或依赖注入提供。
    private static long indexMigrationMs;
    // 保存schemaVersion（String）；由构造器或依赖注入提供。
    private static String schemaVersion;

    // 在本测试类的用例执行前准备共用资源。
    @BeforeAll
    // 准备性能测试所需连接池、迁移与合成数据。
    static void prepare() {
        // 配置测试数据库迁移器，后续指定连接和迁移资源。
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 通过 `.locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true)` 配置或转换当前链中的结果。
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true)
                // 执行尚未应用的数据库迁移。
                .target("14").load().migrate();
        // 创建生成配置（var），初始化参数见当前表达式。
        var config = new HikariConfig();
        // 通过 `config.setJdbcUrl(MYSQL.getJdbcUrl() + (MYSQL.getJdbcUrl().contains("?") ? "&" : "?")` 完成当前依赖调用或数据转换。
        config.setJdbcUrl(MYSQL.getJdbcUrl() + (MYSQL.getJdbcUrl().contains("?") ? "&" : "?")
                // 继续拼接当前表达式所需的文本或数值：+ "rewriteBatchedStatements=true&connectTimeout=2000&socketTimeout=10000");。
                + "rewriteBatchedStatements=true&connectTimeout=2000&socketTimeout=10000");
        // 通过 `config.setUsername(MYSQL.getUsername())` 完成当前依赖调用或数据转换。
        config.setUsername(MYSQL.getUsername());
        // 通过 `config.setPassword(MYSQL.getPassword())` 完成当前依赖调用或数据转换。
        config.setPassword(MYSQL.getPassword());
        // 通过 `config.setMaximumPoolSize(10)` 完成当前依赖调用或数据转换。
        config.setMaximumPoolSize(10);
        // 通过 `config.setMinimumIdle(2)` 完成当前依赖调用或数据转换。
        config.setMinimumIdle(2);
        // 通过 `config.setConnectionTimeout(3000)` 完成当前依赖调用或数据转换。
        config.setConnectionTimeout(3000);
        // 通过 `config.setPoolName("core-read-baseline")` 完成当前依赖调用或数据转换。
        config.setPoolName("core-read-baseline");
        // 把 `new HikariDataSource(config)` 保存到连接池。
        pool = new HikariDataSource(config);
        // 把 `new RecordingDataSource(pool)` 保存到recording。
        recording = new RecordingDataSource(pool);
        // 把 `new JdbcTemplate(recording)` 保存到数据库查询模板。
        jdbc = new JdbcTemplate(recording);
        // 把 `new JdbcPublicProductRepository(jdbc, JSON)` 保存到products。
        products = new JdbcPublicProductRepository(jdbc, JSON);
        // 把 `new JdbcCartRepository(jdbc, JSON)` 保存到carts。
        carts = new JdbcCartRepository(jdbc, JSON);
        // 把 `new JdbcOrderRepository(jdbc, JSON)` 保存到orders。
        orders = new JdbcOrderRepository(jdbc, JSON);
        // 准备合成测试数据；具体参数见本行。
        CorePerformanceDataset.seed(jdbc);
        // 记录单调时钟时间到migrationStart，供后续计算耗时。
        long migrationStart = System.nanoTime();
        // 计算latest（var）：`Flyway.configure().dataSource(pool).locations("classpath:db/migration").placeholderReplacement(false).cleanDi…`。
        var latest = Flyway.configure().dataSource(pool).locations("classpath:db/migration")
                // 通过 `.placeholderReplacement(false).cleanDisabled(true).load()` 配置或转换当前链中的结果。
                .placeholderReplacement(false).cleanDisabled(true).load();
        // 执行尚未应用的数据库迁移。
        latest.migrate();
        // 校验配置或输入；具体参数见本行。
        latest.validate();
        // 把 `(System.nanoTime() - migrationStart) / 1_000_000` 保存到indexMigrationMs。
        indexMigrationMs = (System.nanoTime() - migrationStart) / 1_000_000;
        // 把 `latest.info().current().getVersion().getVersion()` 保存到schemaVersion。
        schemaVersion = latest.info().current().getVersion().getVersion();
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object", Integer.class)).isEqualTo(PRODUCTS);
    }

    // 在本测试类用例结束后释放共用资源。
    @AfterAll
    // 在测试结束时关闭连接池，释放数据库资源。
    static void closePool() {
        // 根据 连接池已提供 决定是否执行此分支。
        if (pool != null) pool.close();
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 记录读取路径耗时、SQL 调用预算及数据库实际执行计划。
    void recordsReadLatencySqlBudgetsAndActualExplainPlans() throws Exception {
        // 创建cases（var），初始化参数见当前表达式。
        var cases = List.of(
                // 通过 `new ReadCase("catalog_page_20", 2, 20, () -> products.findPage(` 完成当前依赖调用或数据转换。
                new ReadCase("catalog_page_20", 2, 20, () -> products.findPage(
                        // 通过 `new PublicProductQuery(null, null, null, null, PublicProductQuery.Sort.CATALOG, 1, 20)).items().size()),` 完成当前依赖调用或数据转换。
                        new PublicProductQuery(null, null, null, null, PublicProductQuery.Sort.CATALOG, 1, 20)).items().size()),
                // 通过 `new ReadCase("search_cards_100", 1, 100, () -> products.findSummariesByIds(` 完成当前依赖调用或数据转换。
                new ReadCase("search_cards_100", 1, 100, () -> products.findSummariesByIds(
                        // 通过 `IntStream.range(0, 100).mapToObj(i -> 1_000_000L + i).toList()).size()),` 完成当前依赖调用或数据转换。
                        IntStream.range(0, 100).mapToObj(i -> 1_000_000L + i).toList()).size()),
                // 通过 `new ReadCase("product_detail_3_skus", 5, 3, () -> products.findDetail(1_000_000L).orElseThrow().skus().size()),` 完成当前依赖调用或数据转换。
                new ReadCase("product_detail_3_skus", 5, 3, () -> products.findDetail(1_000_000L).orElseThrow().skus().size()),
                // 通过 `new ReadCase("cart_100_lines", 2, 100, () -> carts.findActiveCart(OWNER).items().size()),` 完成当前依赖调用或数据转换。
                new ReadCase("cart_100_lines", 2, 100, () -> carts.findActiveCart(OWNER).items().size()),
                // 通过 `new ReadCase("orders_page_20", 3, 20, () -> orders.findOwnedPage(OWNER, null, 0, 20).items().size()))` 完成当前依赖调用或数据转换。
                new ReadCase("orders_page_20", 3, 20, () -> orders.findOwnedPage(OWNER, null, 0, 20).items().size()));
        // 创建results（List<Map<String, Object>>），初始化参数见当前表达式。
        List<Map<String, Object>> results = new ArrayList<>();
        // 逐个处理 cases 中的 read。
        for (ReadCase read : cases) results.add(measure(read));
        // 创建report（Map<String, Object>），初始化参数见当前表达式。
        Map<String, Object> report = new LinkedHashMap<>();
        // 向report写入键 "schemaVersion"，对应值来自 1。
        report.put("schemaVersion", 1);
        // 向report写入键 "generatedAt"，对应值来自 Instant.now().toString(。
        report.put("generatedAt", Instant.now().toString());
        // 向report写入键 "boundary"，对应值来自 "Single-thread repository/JDBC invocation, HikariCP to disposable Docker M…。
        report.put("boundary", "Single-thread repository/JDBC invocation, HikariCP to disposable Docker MySQL; excludes HTTP, auth, Redis, ES and providers.");
        // 向report写入键 "limitations"，对应值来自 "Local warm-cache observation with JDBC capture overhead; no production SL…。
        report.put("limitations", "Local warm-cache observation with JDBC capture overhead; no production SLA or concurrent capacity claim.");
        // 向report写入键 "runtime"，对应值来自 Map.of("java", System.getProperty("java.version"), "database", MYSQL.getDo…。
        report.put("runtime", Map.of("java", System.getProperty("java.version"), "database", MYSQL.getDockerImageName(),
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "poolMaximum", 10, "poolMinimumIdle", 2, "warmupPerCase", WARMUP, "samplesPerCase", SAMPLES));
        // 向report写入键 "dataset"，对应值来自 Map.of("products", PRODUCTS, "skus", PRODUCTS * SKUS_PER_PRODUCT,。
        report.put("dataset", Map.of("products", PRODUCTS, "skus", PRODUCTS * SKUS_PER_PRODUCT,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "inventoryRows", PRODUCTS * SKUS_PER_PRODUCT, "productMedia", PRODUCTS,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "cartLines", 100, "orders", ORDERS, "orderItems", ORDERS * 3));
        // 向report写入键 "populatedUpgrade"，对应值来自 Map.of("fromVersion", "14", "toVersion", schemaVersion,。
        report.put("populatedUpgrade", Map.of("fromVersion", "14", "toVersion", schemaVersion,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "fileRowsBeforeAndAfter", PRODUCTS, "elapsedMs", indexMigrationMs));
        // 向report写入键 "results"，对应值来自 results。
        report.put("results", results);
        // 计算output（Path）：`Path.of(System.getProperty("smartmall.perf.output", "target/performance/core-read-latest.json"))`。
        Path output = Path.of(System.getProperty("smartmall.perf.output", "target/performance/core-read-latest.json"));
        // 确保输出所需目录存在。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 使用 JSON 序列化器把统一响应结构写入输出流。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), report);
        // 逐个处理 results 中的 结果。
        for (var result : results) {
            // 开始校验实际结果 result.get("failures")).as(result.get("name").toString()).isEqualTo(0)，后续链式断言给出期望。
            assertThat(result.get("failures")).as(result.get("name").toString()).isEqualTo(0);
            // 开始校验实际结果 result.get("sqlCounts")).as("SQL count must not grow with result cardinality")，后续链式断言给出期望。
            assertThat(result.get("sqlCounts")).as("SQL count must not grow with result cardinality")
                    // 断言实际值等于期望值 java.util.Collections.nCopies(SAMPLES, result.get("sqlBudget"。
                    .isEqualTo(java.util.Collections.nCopies(SAMPLES, result.get("sqlBudget")));
        }
        // 开始校验实际结果 pool.getHikariPoolMXBean().getActiveConnections()).isZero()，后续链式断言给出期望。
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
    }

    // 运行指定读取用例，记录耗时、SQL 数量及查询计划。
    private Map<String, Object> measure(ReadCase read) throws Exception {
        // 在 `i < WARMUP` 成立期间重复处理当前逻辑。
        for (int i = 0; i < WARMUP; i++) assertThat(read.run().getAsInt()).isEqualTo(read.expectedRows());
        // 创建durations（List<Double>），初始化参数见当前表达式。
        List<Double> durations = new ArrayList<>();
        // 创建sqlCounts（List<Integer>），初始化参数见当前表达式。
        List<Integer> sqlCounts = new ArrayList<>();
        // 构建sampleSql的只读集合，防止后续修改这组初始数据。
        List<SqlCall> sampleSql = List.of();
        // 创建failures（List<String>），初始化参数见当前表达式。
        List<String> failures = new ArrayList<>();
        // 在 `i < SAMPLES` 成立期间重复处理当前逻辑。
        for (int i = 0; i < SAMPLES; i++) {
            // 通过 `recording.begin()` 完成当前依赖调用或数据转换。
            recording.begin();
            // 记录单调时钟时间到开始时间，供后续计算耗时。
            long start = System.nanoTime();
            // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
            try {
                // 开始校验实际结果 read.run().getAsInt()).isEqualTo(read.expectedRows())，后续链式断言给出期望。
                assertThat(read.run().getAsInt()).isEqualTo(read.expectedRows());
            // 捕获 RuntimeException | AssertionError failure，进入下方统一转换或资源处理逻辑。
            } catch (RuntimeException | AssertionError failure) {
                // 向当前集合加入元素：failures.add(failure.getClass().getSimpleName())。
                failures.add(failure.getClass().getSimpleName());
            // 无论正常返回还是抛出异常，都执行此处的资源或线程上下文清理。
            } finally {
                // 向当前集合加入元素：durations.add((System.nanoTime() - start) / 1_000_000d)。
                durations.add((System.nanoTime() - start) / 1_000_000d);
                // 计算calls（var）：`recording.end()`。
                var calls = recording.end();
                // 向当前集合加入元素：sqlCounts.add(calls.size())。
                sqlCounts.add(calls.size());
                // 根据 `i == 0` 决定是否执行此分支。
                if (i == 0) sampleSql = calls;
            }
        }
        // 计算sorted（var）：`durations.stream().sorted().toList()`。
        var sorted = durations.stream().sorted().toList();
        // 创建plans（List<Map<String, Object>>），初始化参数见当前表达式。
        List<Map<String, Object>> plans = new ArrayList<>();
        // 逐个处理 sampleSql 中的 call。
        for (SqlCall call : sampleSql) {
            // 执行数据库单值查询，把结果保存到plan。
            String plan = jdbc.queryForObject("EXPLAIN FORMAT=JSON " + call.sql(), String.class, call.arguments().toArray());
            // 执行数据库单值查询，把结果保存到实际值。
            String actual = jdbc.queryForObject("EXPLAIN ANALYZE " + call.sql(), String.class, call.arguments().toArray());
            // 向当前集合加入元素：plans.add(Map.of("sql", call.sql(), "arguments", call.arguments(), "plan", JSON.readTree(plan), "analyze", ac…。
            plans.add(Map.of("sql", call.sql(), "arguments", call.arguments(), "plan", JSON.readTree(plan), "analyze", actual));
        }
        // 创建结果（Map<String, Object>），初始化参数见当前表达式。
        Map<String, Object> result = new LinkedHashMap<>();
        // 向结果写入键 "name"，对应值来自 read.name(。
        result.put("name", read.name());
        // 向结果写入键 "expectedRows"，对应值来自 read.expectedRows(。
        result.put("expectedRows", read.expectedRows());
        // 向结果写入键 "samples"，对应值来自 SAMPLES。
        result.put("samples", SAMPLES);
        // 向结果写入键 "p50Ms"，对应值来自 sorted.get((int) Math.ceil(SAMPLES * 0.50) - 1。
        result.put("p50Ms", sorted.get((int) Math.ceil(SAMPLES * 0.50) - 1));
        // 向结果写入键 "p95Ms"，对应值来自 sorted.get((int) Math.ceil(SAMPLES * 0.95) - 1。
        result.put("p95Ms", sorted.get((int) Math.ceil(SAMPLES * 0.95) - 1));
        // 向结果写入键 "maxMs"，对应值来自 sorted.getLast(。
        result.put("maxMs", sorted.getLast());
        // 向结果写入键 "failures"，对应值来自 failures.size(。
        result.put("failures", failures.size());
        // 向结果写入键 "errorRate"，对应值来自 failures.size() / (double) SAMPLES。
        result.put("errorRate", failures.size() / (double) SAMPLES);
        // 向结果写入键 "failureTypes"，对应值来自 failures。
        result.put("failureTypes", failures);
        // 向结果写入键 "durationsMs"，对应值来自 durations。
        result.put("durationsMs", durations);
        // 向结果写入键 "sqlBudget"，对应值来自 read.sqlBudget(。
        result.put("sqlBudget", read.sqlBudget());
        // 向结果写入键 "sqlCounts"，对应值来自 sqlCounts。
        result.put("sqlCounts", sqlCounts);
        // 向结果写入键 "explain"，对应值来自 plans。
        result.put("explain", plans);
        // 向当前程序标准输出报告处理结果。
        System.out.printf("baseline case=%s p50Ms=%.3f p95Ms=%.3f queries=%s failures=%d%n",
                // 读取名称，用于当前调用的参数或返回值。
                read.name(), result.get("p50Ms"), result.get("p95Ms"), sqlCounts.stream().distinct().toList(), failures.size());
        // 返回 结果，作为当前方法的处理结果。
        return result;
    }

    // 验证 CoreReadPathBaseline 的实现、边界和失败处理；下方用例给出具体场景。
    private record ReadCase(String name, int sqlBudget, int expectedRows, IntSupplier run) { }
    // 验证 CoreReadPathBaseline 的实现、边界和失败处理；下方用例给出具体场景。
    private record SqlCall(String sql, List<Object> arguments) { }

    /** Records prepared statement executions without logging credentials or driver diagnostics. */
    // 验证 CoreReadPathBaseline 的实现、边界和失败处理；下方用例给出具体场景。
    private static final class RecordingDataSource extends AbstractDataSource {
        // 保存被包装对象（HikariDataSource）；由构造器或依赖注入提供。
        private final HikariDataSource delegate;
        // 初始化calls（ThreadLocal<List<SqlCall>>），保存当前对象需要的状态。
        private final ThreadLocal<List<SqlCall>> calls = new ThreadLocal<>();
        // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
        RecordingDataSource(HikariDataSource delegate) { this.delegate = delegate; }
        // 开始本轮 SQL 调用采集，重置先前样本。
        void begin() { calls.set(new ArrayList<>()); }
        // 结束本轮 SQL 调用采集并返回当前记录。
        List<SqlCall> end() { var captured = List.copyOf(calls.get()); calls.remove(); return captured; }
        // 实现或覆盖父类型约定的方法，签名由编译器检查。
        @Override public Connection getConnection() throws java.sql.SQLException { return wrap(delegate.getConnection()); }
        // 实现或覆盖父类型约定的方法，签名由编译器检查。
        @Override public Connection getConnection(String username, String password) throws java.sql.SQLException {
            // 取得底层数据库连接并包装，供当前测试统计 SQL 调用。
            return wrap(delegate.getConnection(username, password));
        }
        // 使用代理包装数据库连接，在转发调用的同时收集所需观测。
        private Connection wrap(Connection connection) {
            // 返回条件判断结果：`(Connection)Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class}, (prox…`。
            return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[] {Connection.class},
                    // 将 `(proxy, method, args) -> {` 作为当前调用的后续参数传入。
                    (proxy, method, args) -> {
                        // 计算结果（Object）：`invoke(connection, method, args)`。
                        Object result = invoke(connection, method, args);
                        // 根据 `method.getName().equals("prepareStatement") && args[0] instanceof String sql` 决定是否执行此分支。
                        if (method.getName().equals("prepareStatement") && args[0] instanceof String sql) {
                            // 返回 `wrapStatement((PreparedStatement)result, sql)`，作为当前方法的处理结果。
                            return wrapStatement((PreparedStatement) result, sql);
                        }
                        // 返回 结果，作为当前方法的处理结果。
                        return result;
                    });
        }
        // 包装 SQL 语句对象，记录查询文本及参数。
        private PreparedStatement wrapStatement(PreparedStatement statement, String sql) {
            // 创建值集合（Map<Integer, Object>），初始化参数见当前表达式。
            Map<Integer, Object> values = new TreeMap<>();
            // 返回条件判断结果：`(PreparedStatement)Proxy.newProxyInstance(PreparedStatement.class.getClassLoader(), new Class<?>[]{PreparedSt…`。
            return (PreparedStatement) Proxy.newProxyInstance(PreparedStatement.class.getClassLoader(),
                    // 将 `new Class<?>[] {PreparedStatement.class}, (proxy, method, args) -> {` 作为当前调用的后续参数传入。
                    new Class<?>[] {PreparedStatement.class}, (proxy, method, args) -> {
                        // 根据 `method.getName().startsWith("set") && args != null && args.length >= 2 && args[0] instanceof Integer index` 决定是否执行此分支。
                        if (method.getName().startsWith("set") && args != null && args.length >= 2
                                // 声明索引（Integer），稍后根据实际执行结果赋值。
                                && args[0] instanceof Integer index) {
                            // 向值集合写入键 index，对应值来自 method.getName().equals("setNull") ? null : args[1]。
                            values.put(index, method.getName().equals("setNull") ? null : args[1]);
                        }
                        // 根据 `method.getName().equals("executeQuery") && calls.get() != null` 决定是否执行此分支。
                        if (method.getName().equals("executeQuery") && calls.get() != null) {
                            // 向当前集合加入元素：calls.get().add(new SqlCall(sql, new ArrayList<>(values.values())))。
                            calls.get().add(new SqlCall(sql, new ArrayList<>(values.values())));
                        }
                        // 返回 `invoke(statement, method, args)`，作为当前方法的处理结果。
                        return invoke(statement, method, args);
                    });
        }
        // 通过反射调用底层方法，并保留被调用对象的原始异常。
        private Object invoke(Object target, Method method, Object[] args) throws Throwable {
            // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
            try { return method.invoke(target, args); }
            // 捕获 InvocationTargetException failure) { throw failure.getCause(，进入下方统一转换或资源处理逻辑。
            catch (InvocationTargetException failure) { throw failure.getCause(); }
        }
    }
}
