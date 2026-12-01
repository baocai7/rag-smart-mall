// 声明 com.example.smartmall.migration 包，归属数据库迁移测试。
package com.example.smartmall.migration;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 Files，用于字节编码与文件路径处理。
import java.nio.file.Files;
// 引入 Path，用于字节编码与文件路径处理。
import java.nio.file.Path;
// 引入 Connection，用于JDBC 数据库接口。
import java.sql.Connection;
// 引入 DriverManager，用于JDBC 数据库接口。
import java.sql.DriverManager;
// 引入 ResultSet，用于JDBC 数据库接口。
import java.sql.ResultSet;
// 引入 SQLException，用于JDBC 数据库接口。
import java.sql.SQLException;
// 引入 Statement，用于JDBC 数据库接口。
import java.sql.Statement;
// 引入 Flyway，用于当前实现所需的第三方类型。
import org.flywaydb.core.Flyway;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 FileSystemResource，用于Spring 框架组件与集成接口。
import org.springframework.core.io.FileSystemResource;
// 引入 ScriptUtils，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.datasource.init.ScriptUtils;
// 引入 MySQLContainer，用于测试容器依赖。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入 DockerImageName，用于测试容器依赖。
import org.testcontainers.utility.DockerImageName;

// 启用 Testcontainers 生命周期管理，为集成测试提供隔离依赖。
@Testcontainers
// 验证 TransactionDemoSeed 的实现、边界和失败处理；下方用例给出具体场景。
class TransactionDemoSeedIT {

    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container
    // 定义 MYSQL 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 通过 `DockerImageName.parse("mysql:8.0.36"))` 完成当前依赖调用或数据转换。
            DockerImageName.parse("mysql:8.0.36"))
            // 通过 `.withDatabaseName("smart_mall_transaction_demo_seed_it")` 配置或转换当前链中的结果。
            .withDatabaseName("smart_mall_transaction_demo_seed_it")
            // 通过 `.withUsername("smart_mall_test")` 配置或转换当前链中的结果。
            .withUsername("smart_mall_test")
            // 通过 `.withPassword("smart_mall_test_password")` 配置或转换当前链中的结果。
            .withPassword("smart_mall_test_password");

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证交易种子可重复导入，并覆盖核心订单状态。
    void transactionSeedIsRepeatableAndCoversCoreOrderStates() throws Exception {
        // 计算flyway（Flyway）：`Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()).locations("classp…`。
        Flyway flyway = Flyway.configure()
                // 通过 `.dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())` 配置或转换当前链中的结果。
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 通过 `.locations("classpath:db/migration")` 配置或转换当前链中的结果。
                .locations("classpath:db/migration")
                // 通过 `.placeholderReplacement(false)` 配置或转换当前链中的结果。
                .placeholderReplacement(false)
                // 通过 `.cleanDisabled(true)` 配置或转换当前链中的结果。
                .cleanDisabled(true)
                // 通过 `.load()` 配置或转换当前链中的结果。
                .load();
        // 执行尚未应用的数据库迁移。
        flyway.migrate();

        // 计算backend（Path）：`locateFromBackend(".")`。
        Path backend = locateFromBackend(".");
        // 执行当前测试所需的种子数据 SQL。
        load(backend.resolve("deploy/seed/catalog-demo.sql"));
        // 执行当前测试所需的种子数据 SQL。
        load(backend.resolve("deploy/seed/transaction-demo.sql"));
        // 计算first（Snapshot）：`snapshot()`。
        Snapshot first = snapshot();
        // 执行当前测试所需的种子数据 SQL。
        load(backend.resolve("deploy/seed/transaction-demo.sql"));
        // 计算second（Snapshot）：`snapshot()`。
        Snapshot second = snapshot();

        // 开始校验实际结果 second).isEqualTo(first)，后续链式断言给出期望。
        assertThat(second).isEqualTo(first);
        // 开始校验实际结果 second).isEqualTo(new Snapshot(1, 1, 1, 2, 6, 6, 6, 6, 6, 1, 2, 6))，后续链式断言给出期望。
        assertThat(second).isEqualTo(new Snapshot(1, 1, 1, 2, 6, 6, 6, 6, 6, 1, 2, 6));
        // 开始校验实际结果 flyway.info().current().getVersion().getVersion()).isEqualTo("12")，后续链式断言给出期望。
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("12");
        // 开始校验实际结果 flyway.migrate().migrationsExecuted).isZero()，后续链式断言给出期望。
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    // 执行当前测试所需的种子数据 SQL。
    private void load(Path seed) throws Exception {
        // 开始校验实际结果 seed).isRegularFile()，后续链式断言给出期望。
        assertThat(seed).isRegularFile();
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (Connection connection = connection()) {
            // 通过 `ScriptUtils.executeSqlScript(connection, new FileSystemResource(seed))` 完成当前依赖调用或数据转换。
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(seed));
        }
    }

    // 读取当前测试或适配器关注的计数与状态，构造可比较的快照。
    private Snapshot snapshot() throws SQLException {
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            // 创建并返回 Snapshot 结果，字段值由当前表达式给出。
            return new Snapshot(
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM sys_user WHERE id = 88000001"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM sys_user_address WHERE id = 880010001"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_cart WHERE id = 880020001 AND status = 'ACTIVE'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_cart_item WHERE cart_id = 880020001"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_order WHERE order_no LIKE 'DEMO-ORDER-%'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(DISTINCT status) FROM mall_order WHERE order_no LIKE 'DEMO-ORDER-%'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_order_item WHERE order_id BETWEEN 880030001 AND 880030006"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_payment WHERE payment_no LIKE 'DEMO-PAY-%'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_order_status_log WHERE order_id BETWEEN 880030001 AND 880030006"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_inventory_log WHERE id = 880080001"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_shipment WHERE shipment_no LIKE 'DEMO-SHIP-%'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_shipment_event WHERE id BETWEEN 880100001 AND 880100006"));
        }
    }

    // 取得测试数据库连接，供样例数据与迁移校验使用。
    private Connection connection() throws SQLException {
        // 返回 `DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())`，作为当前方法的处理结果。
        return DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
    }

    // 定位后端目录中的测试资源，并兼容不同工作目录。
    private Path locateFromBackend(String relativePath) {
        // 计算workingDirectory（Path）：`Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize()`。
        Path workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        // 计算fromModule（Path）：`workingDirectory.resolve("../").resolve(relativePath).normalize()`。
        Path fromModule = workingDirectory.resolve("../").resolve(relativePath).normalize();
        // 计算fromBackend（Path）：`workingDirectory.resolve(relativePath).normalize()`。
        Path fromBackend = workingDirectory.resolve(relativePath).normalize();
        // 返回 `Files.exists(fromModule) ? fromModule : fromBackend`，作为当前方法的处理结果。
        return Files.exists(fromModule) ? fromModule : fromBackend;
    }

    // 执行测试统计查询，并把第一列读取为整数。
    private int queryInt(Statement statement, String sql) throws SQLException {
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (ResultSet result = statement.executeQuery(sql)) {
            // 开始校验实际结果 result.next()).isTrue()，后续链式断言给出期望。
            assertThat(result.next()).isTrue();
            // 返回 `result.getInt(1)`，作为当前方法的处理结果。
            return result.getInt(1);
        }
    }

    // 验证 TransactionDemoSeed 的实现、边界和失败处理；下方用例给出具体场景。
    private record Snapshot(
            // 定义记录字段 users（users），类型为 int。
            int users,
            // 定义记录字段 addresses（addresses），类型为 int。
            int addresses,
            // 定义记录字段 carts（carts），类型为 int。
            int carts,
            // 定义记录字段 cartItems（cartItems），类型为 int。
            int cartItems,
            // 定义记录字段 orders（orders），类型为 int。
            int orders,
            // 定义记录字段 orderStatuses（orderStatuses），类型为 int。
            int orderStatuses,
            // 定义记录字段 orderItems（orderItems），类型为 int。
            int orderItems,
            // 定义记录字段 payments（payments），类型为 int。
            int payments,
            // 定义记录字段 statusLogs（statusLogs），类型为 int。
            int statusLogs,
            // 定义记录字段 inventoryLogs（inventoryLogs），类型为 int。
            int inventoryLogs,
            // 定义记录字段 shipments（shipments），类型为 int。
            int shipments,
            // 定义记录字段 shipmentEvents（shipmentEvents），类型为 int。
            int shipmentEvents) {
    }
}
