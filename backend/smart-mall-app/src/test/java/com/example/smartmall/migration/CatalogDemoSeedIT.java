// 声明 com.example.smartmall.migration 包，归属数据库迁移测试。
package com.example.smartmall.migration;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 Files，用于字节编码与文件路径处理。
import java.nio.file.Files;
// 引入 Path，用于字节编码与文件路径处理。
import java.nio.file.Path;
// 引入 MessageDigest，用于密码学随机数及密钥处理。
import java.security.MessageDigest;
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
// 引入 HexFormat，用于集合、空值包装或通用工具。
import java.util.HexFormat;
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
// 验证 CatalogDemoSeed 的实现、边界和失败处理；下方用例给出具体场景。
class CatalogDemoSeedIT {

    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container
    // 定义 MYSQL 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 通过 `DockerImageName.parse("mysql:8.0.36"))` 完成当前依赖调用或数据转换。
            DockerImageName.parse("mysql:8.0.36"))
            // 通过 `.withDatabaseName("smart_mall_catalog_demo_seed_it")` 配置或转换当前链中的结果。
            .withDatabaseName("smart_mall_catalog_demo_seed_it")
            // 通过 `.withUsername("smart_mall_test")` 配置或转换当前链中的结果。
            .withUsername("smart_mall_test")
            // 通过 `.withPassword("smart_mall_test_password")` 配置或转换当前链中的结果。
            .withPassword("smart_mall_test_password");

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证商品演示种子可重复导入，且文件元数据与仓库资源一致。
    void catalogSeedIsRepeatableAndMatchesRepositoryAssets() throws Exception {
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

        // 计算seed（Path）：`locateFromBackend("deploy/seed/catalog-demo.sql")`。
        Path seed = locateFromBackend("deploy/seed/catalog-demo.sql");
        // 执行当前测试所需的种子数据 SQL。
        load(seed);
        // 计算first（SeedSnapshot）：`snapshot()`。
        SeedSnapshot first = snapshot();
        // 执行当前测试所需的种子数据 SQL。
        load(seed);
        // 计算second（SeedSnapshot）：`snapshot()`。
        SeedSnapshot second = snapshot();

        // 开始校验实际结果 second).isEqualTo(first)，后续链式断言给出期望。
        assertThat(second).isEqualTo(first);
        // 开始校验实际结果 second).isEqualTo(new SeedSnapshot(12, 9, 4, 25, 24, 1, 12, 9, 25, 1, 10))，后续链式断言给出期望。
        assertThat(second).isEqualTo(new SeedSnapshot(12, 9, 4, 25, 24, 1, 12, 9, 25, 1, 10));
        // 开始校验实际结果 flyway.info().current().getVersion().getVersion()).isEqualTo("12")，后续链式断言给出期望。
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("12");
        // 开始校验实际结果 flyway.migrate().migrationsExecuted).isZero()，后续链式断言给出期望。
        assertThat(flyway.migrate().migrationsExecuted).isZero();

        // 核对种子数据中的文件元信息和仓库实际资源。
        verifyFileMetadata(locateFromRepository("mall-ui-prototype/assets/products"));
    }

    // 执行当前测试所需的种子数据 SQL。
    private void load(Path seed) throws Exception {
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (Connection connection = connection();
                // 计算SQL语句对象（Statement）：`connection.createStatement()`。
                Statement statement = connection.createStatement()) {
            // 通过 `statement.execute("SET @demo_bucket = 'smart-mall-demo-seed-it'")` 完成当前依赖调用或数据转换。
            statement.execute("SET @demo_bucket = 'smart-mall-demo-seed-it'");
            // 通过 `ScriptUtils.executeSqlScript(connection, new FileSystemResource(seed))` 完成当前依赖调用或数据转换。
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(seed));
        }
    }

    // 读取当前测试或适配器关注的计数与状态，构造可比较的快照。
    private SeedSnapshot snapshot() throws SQLException {
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (Connection connection = connection();
                // 计算SQL语句对象（Statement）：`connection.createStatement()`。
                Statement statement = connection.createStatement()) {
            // 创建并返回 SeedSnapshot 结果，字段值由当前表达式给出。
            return new SeedSnapshot(
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_product WHERE product_no LIKE 'DEMO-SPU-%'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_product WHERE product_no LIKE 'DEMO-SPU-%' AND status = 'ON_SALE'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(DISTINCT status) FROM mall_product WHERE product_no LIKE 'DEMO-SPU-%'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_sku WHERE sku_code LIKE 'DEMO-%'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_sku WHERE sku_code LIKE 'DEMO-%' AND status = 'ENABLED'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_sku WHERE sku_code LIKE 'DEMO-%' AND status = 'DISABLED'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_product_media WHERE id BETWEEN 88040001 AND 88040012 AND is_main = 1"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM sys_file_object WHERE id BETWEEN 88030001 AND 88030009 AND status = 'ACTIVE'"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_inventory WHERE id BETWEEN 88060001 AND 88060025"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM mall_inventory WHERE id BETWEEN 88060001 AND 88060025 AND available_qty = 0"),
                    // 执行测试统计查询，并把第一列读取为整数。
                    queryInt(statement, "SELECT COUNT(*) FROM ops_outbox_event WHERE id BETWEEN 88070001 AND 88070010 AND status = 'NEW'"));
        }
    }

    // 核对种子数据中的文件元信息和仓库实际资源。
    private void verifyFileMetadata(Path assetDirectory) throws Exception {
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (Connection connection = connection();
                // 计算SQL语句对象（Statement）：`connection.createStatement()`。
                Statement statement = connection.createStatement();
                // 计算查询行（ResultSet）：`statement.executeQuery("SELECT original_name, size_bytes, LOWER(HEX(sha256)) AS sha256_hex\nFROM sys_file_obj…`。
                // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
                // 该语句涉及的数据表：sys_file_object。
                // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
                // WHERE：限定有效记录及参数指定的范围，详细表达式见字符串。
                // ORDER BY：指定结果顺序，详细表达式见字符串。
                ResultSet rows = statement.executeQuery("""
                        SELECT original_name, size_bytes, LOWER(HEX(sha256)) AS sha256_hex
                        FROM sys_file_object
                        WHERE id BETWEEN 88030001 AND 88030009
                        ORDER BY id
                        """)) {
            // 计算数量（int）：0。
            int count = 0;
            // 在 `(rows.next())` 成立期间重复处理当前逻辑。
            while (rows.next()) {
                // 计算asset（Path）：`assetDirectory.resolve(rows.getString("original_name"))`。
                Path asset = assetDirectory.resolve(rows.getString("original_name"));
                // 开始校验实际结果 asset).isRegularFile()，后续链式断言给出期望。
                assertThat(asset).isRegularFile();
                // 开始校验实际结果 rows.getLong("size_bytes")).isEqualTo(Files.size(asset))，后续链式断言给出期望。
                assertThat(rows.getLong("size_bytes")).isEqualTo(Files.size(asset));
                // 计算actualHash（String）：`HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(asset)))`。
                String actualHash = HexFormat.of().formatHex(
                        // 通过 `MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(asset)))` 完成当前依赖调用或数据转换。
                        MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(asset)));
                // 开始校验实际结果 rows.getString("sha256_hex")).isEqualTo(actualHash)，后续链式断言给出期望。
                assertThat(rows.getString("sha256_hex")).isEqualTo(actualHash);
                // 传入 `count++;`，用于当前表达式的数据或参数组合。
                count++;
            }
            // 开始校验实际结果 count).isEqualTo(9)，后续链式断言给出期望。
            assertThat(count).isEqualTo(9);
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

    // 定位仓库根目录中的测试资源。
    private Path locateFromRepository(String relativePath) {
        // 计算backend（Path）：`locateFromBackend(".")`。
        Path backend = locateFromBackend(".");
        // 返回 `backend.resolve("../").resolve(relativePath).normalize()`，作为当前方法的处理结果。
        return backend.resolve("../").resolve(relativePath).normalize();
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

    // 验证 CatalogDemoSeed 的实现、边界和失败处理；下方用例给出具体场景。
    private record SeedSnapshot(
            // 定义记录字段 products（products），类型为 int。
            int products,
            // 定义记录字段 onSaleProducts（onSaleProducts），类型为 int。
            int onSaleProducts,
            // 定义记录字段 productStatuses（productStatuses），类型为 int。
            int productStatuses,
            // 定义记录字段 skus（skus），类型为 int。
            int skus,
            // 定义记录字段 enabledSkus（enabledSkus），类型为 int。
            int enabledSkus,
            // 定义记录字段 disabledSkus（disabledSkus），类型为 int。
            int disabledSkus,
            // 定义记录字段 mainMedia（mainMedia），类型为 int。
            int mainMedia,
            // 定义记录字段 files（files），类型为 int。
            int files,
            // 定义记录字段 inventoryRows（inventoryRows），类型为 int。
            int inventoryRows,
            // 定义记录字段 outOfStockRows（outOfStockRows），类型为 int。
            int outOfStockRows,
            // 定义记录字段 outboxEvents（outboxEvents），类型为 int。
            int outboxEvents) {
    }
}
