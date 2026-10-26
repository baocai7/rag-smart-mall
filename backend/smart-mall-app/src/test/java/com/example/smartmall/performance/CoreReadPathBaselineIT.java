package com.example.smartmall.performance;

import static org.assertj.core.api.Assertions.assertThat;
import static com.example.smartmall.performance.CorePerformanceDataset.*;

import com.example.smartmall.catalog.domain.PublicProductQuery;
import com.example.smartmall.catalog.infrastructure.JdbcPublicProductRepository;
import com.example.smartmall.trade.infrastructure.JdbcCartRepository;
import com.example.smartmall.trade.infrastructure.JdbcOrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntSupplier;
import java.util.stream.IntStream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.AbstractDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Repository/JDBC baseline, not an HTTP load test or a production latency acceptance gate. */
@Testcontainers
class CoreReadPathBaselineIT {
    private static final int WARMUP = 5;
    private static final int SAMPLES = 30;
    private static final ObjectMapper JSON = new ObjectMapper();

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("core_read_baseline_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");

    private static HikariDataSource pool;
    private static RecordingDataSource recording;
    private static JdbcTemplate jdbc;
    private static JdbcPublicProductRepository products;
    private static JdbcCartRepository carts;
    private static JdbcOrderRepository orders;
    private static long indexMigrationMs;
    private static String schemaVersion;

    @BeforeAll
    static void prepare() {
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true)
                .target("14").load().migrate();
        var config = new HikariConfig();
        config.setJdbcUrl(MYSQL.getJdbcUrl() + (MYSQL.getJdbcUrl().contains("?") ? "&" : "?")
                + "rewriteBatchedStatements=true&connectTimeout=2000&socketTimeout=10000");
        config.setUsername(MYSQL.getUsername());
        config.setPassword(MYSQL.getPassword());
        config.setMaximumPoolSize(10);
        config.setMinimumIdle(2);
        config.setConnectionTimeout(3000);
        config.setPoolName("core-read-baseline");
        pool = new HikariDataSource(config);
        recording = new RecordingDataSource(pool);
        jdbc = new JdbcTemplate(recording);
        products = new JdbcPublicProductRepository(jdbc, JSON);
        carts = new JdbcCartRepository(jdbc, JSON);
        orders = new JdbcOrderRepository(jdbc, JSON);
        CorePerformanceDataset.seed(jdbc);
        long migrationStart = System.nanoTime();
        var latest = Flyway.configure().dataSource(pool).locations("classpath:db/migration")
                .placeholderReplacement(false).cleanDisabled(true).load();
        latest.migrate();
        latest.validate();
        indexMigrationMs = (System.nanoTime() - migrationStart) / 1_000_000;
        schemaVersion = latest.info().current().getVersion().getVersion();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object", Integer.class)).isEqualTo(PRODUCTS);
    }

    @AfterAll
    static void closePool() {
        if (pool != null) pool.close();
    }

    @Test
    void recordsReadLatencySqlBudgetsAndActualExplainPlans() throws Exception {
        var cases = List.of(
                new ReadCase("catalog_page_20", 2, 20, () -> products.findPage(
                        new PublicProductQuery(null, null, null, null, PublicProductQuery.Sort.CATALOG, 1, 20)).items().size()),
                new ReadCase("search_cards_100", 1, 100, () -> products.findSummariesByIds(
                        IntStream.range(0, 100).mapToObj(i -> 1_000_000L + i).toList()).size()),
                new ReadCase("product_detail_3_skus", 5, 3, () -> products.findDetail(1_000_000L).orElseThrow().skus().size()),
                new ReadCase("cart_100_lines", 2, 100, () -> carts.findActiveCart(OWNER).items().size()),
                new ReadCase("orders_page_20", 3, 20, () -> orders.findOwnedPage(OWNER, null, 0, 20).items().size()));
        List<Map<String, Object>> results = new ArrayList<>();
        for (ReadCase read : cases) results.add(measure(read));
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("schemaVersion", 1);
        report.put("generatedAt", Instant.now().toString());
        report.put("boundary", "Single-thread repository/JDBC invocation, HikariCP to disposable Docker MySQL; excludes HTTP, auth, Redis, ES and providers.");
        report.put("limitations", "Local warm-cache observation with JDBC capture overhead; no production SLA or concurrent capacity claim.");
        report.put("runtime", Map.of("java", System.getProperty("java.version"), "database", MYSQL.getDockerImageName(),
                "poolMaximum", 10, "poolMinimumIdle", 2, "warmupPerCase", WARMUP, "samplesPerCase", SAMPLES));
        report.put("dataset", Map.of("products", PRODUCTS, "skus", PRODUCTS * SKUS_PER_PRODUCT,
                "inventoryRows", PRODUCTS * SKUS_PER_PRODUCT, "productMedia", PRODUCTS,
                "cartLines", 100, "orders", ORDERS, "orderItems", ORDERS * 3));
        report.put("populatedUpgrade", Map.of("fromVersion", "14", "toVersion", schemaVersion,
                "fileRowsBeforeAndAfter", PRODUCTS, "elapsedMs", indexMigrationMs));
        report.put("results", results);
        Path output = Path.of(System.getProperty("smartmall.perf.output", "target/performance/core-read-latest.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), report);
        for (var result : results) {
            assertThat(result.get("failures")).as(result.get("name").toString()).isEqualTo(0);
            assertThat(result.get("sqlCounts")).as("SQL count must not grow with result cardinality")
                    .isEqualTo(java.util.Collections.nCopies(SAMPLES, result.get("sqlBudget")));
        }
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
    }

    private Map<String, Object> measure(ReadCase read) throws Exception {
        for (int i = 0; i < WARMUP; i++) assertThat(read.run().getAsInt()).isEqualTo(read.expectedRows());
        List<Double> durations = new ArrayList<>();
        List<Integer> sqlCounts = new ArrayList<>();
        List<SqlCall> sampleSql = List.of();
        List<String> failures = new ArrayList<>();
        for (int i = 0; i < SAMPLES; i++) {
            recording.begin();
            long start = System.nanoTime();
            try {
                assertThat(read.run().getAsInt()).isEqualTo(read.expectedRows());
            } catch (RuntimeException | AssertionError failure) {
                failures.add(failure.getClass().getSimpleName());
            } finally {
                durations.add((System.nanoTime() - start) / 1_000_000d);
                var calls = recording.end();
                sqlCounts.add(calls.size());
                if (i == 0) sampleSql = calls;
            }
        }
        var sorted = durations.stream().sorted().toList();
        List<Map<String, Object>> plans = new ArrayList<>();
        for (SqlCall call : sampleSql) {
            String plan = jdbc.queryForObject("EXPLAIN FORMAT=JSON " + call.sql(), String.class, call.arguments().toArray());
            String actual = jdbc.queryForObject("EXPLAIN ANALYZE " + call.sql(), String.class, call.arguments().toArray());
            plans.add(Map.of("sql", call.sql(), "arguments", call.arguments(), "plan", JSON.readTree(plan), "analyze", actual));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", read.name());
        result.put("expectedRows", read.expectedRows());
        result.put("samples", SAMPLES);
        result.put("p50Ms", sorted.get((int) Math.ceil(SAMPLES * 0.50) - 1));
        result.put("p95Ms", sorted.get((int) Math.ceil(SAMPLES * 0.95) - 1));
        result.put("maxMs", sorted.getLast());
        result.put("failures", failures.size());
        result.put("errorRate", failures.size() / (double) SAMPLES);
        result.put("failureTypes", failures);
        result.put("durationsMs", durations);
        result.put("sqlBudget", read.sqlBudget());
        result.put("sqlCounts", sqlCounts);
        result.put("explain", plans);
        System.out.printf("baseline case=%s p50Ms=%.3f p95Ms=%.3f queries=%s failures=%d%n",
                read.name(), result.get("p50Ms"), result.get("p95Ms"), sqlCounts.stream().distinct().toList(), failures.size());
        return result;
    }

    private record ReadCase(String name, int sqlBudget, int expectedRows, IntSupplier run) { }
    private record SqlCall(String sql, List<Object> arguments) { }

    /** Records prepared statement executions without logging credentials or driver diagnostics. */
    private static final class RecordingDataSource extends AbstractDataSource {
        private final HikariDataSource delegate;
        private final ThreadLocal<List<SqlCall>> calls = new ThreadLocal<>();
        RecordingDataSource(HikariDataSource delegate) { this.delegate = delegate; }
        void begin() { calls.set(new ArrayList<>()); }
        List<SqlCall> end() { var captured = List.copyOf(calls.get()); calls.remove(); return captured; }
        @Override public Connection getConnection() throws java.sql.SQLException { return wrap(delegate.getConnection()); }
        @Override public Connection getConnection(String username, String password) throws java.sql.SQLException {
            return wrap(delegate.getConnection(username, password));
        }
        private Connection wrap(Connection connection) {
            return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[] {Connection.class},
                    (proxy, method, args) -> {
                        Object result = invoke(connection, method, args);
                        if (method.getName().equals("prepareStatement") && args[0] instanceof String sql) {
                            return wrapStatement((PreparedStatement) result, sql);
                        }
                        return result;
                    });
        }
        private PreparedStatement wrapStatement(PreparedStatement statement, String sql) {
            Map<Integer, Object> values = new TreeMap<>();
            return (PreparedStatement) Proxy.newProxyInstance(PreparedStatement.class.getClassLoader(),
                    new Class<?>[] {PreparedStatement.class}, (proxy, method, args) -> {
                        if (method.getName().startsWith("set") && args != null && args.length >= 2
                                && args[0] instanceof Integer index) {
                            values.put(index, method.getName().equals("setNull") ? null : args[1]);
                        }
                        if (method.getName().equals("executeQuery") && calls.get() != null) {
                            calls.get().add(new SqlCall(sql, new ArrayList<>(values.values())));
                        }
                        return invoke(statement, method, args);
                    });
        }
        private Object invoke(Object target, Method method, Object[] args) throws Throwable {
            try { return method.invoke(target, args); }
            catch (InvocationTargetException failure) { throw failure.getCause(); }
        }
    }
}
