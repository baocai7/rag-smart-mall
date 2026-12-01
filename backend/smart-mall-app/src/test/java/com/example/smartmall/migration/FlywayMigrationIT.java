// 声明 com.example.smartmall.migration 包，归属数据库迁移测试。
package com.example.smartmall.migration;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;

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
// 引入 MigrationVersion，用于当前实现所需的第三方类型。
import org.flywaydb.core.api.MigrationVersion;
// 引入 MigrateResult，用于当前实现所需的第三方类型。
import org.flywaydb.core.api.output.MigrateResult;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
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
// 验证 FlywayMigration 的实现、边界和失败处理；下方用例给出具体场景。
class FlywayMigrationIT {

    // 定义 MYSQL_IMAGE 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final DockerImageName MYSQL_IMAGE = DockerImageName.parse("mysql:8.0.36");

    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container
    // 定义 MYSQL 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            // 通过 `.withDatabaseName("smart_mall_migration_it")` 配置或转换当前链中的结果。
            .withDatabaseName("smart_mall_migration_it")
            // 通过 `.withUsername("smart_mall_test")` 配置或转换当前链中的结果。
            .withUsername("smart_mall_test")
            // 通过 `.withPassword("smart_mall_test_password")` 配置或转换当前链中的结果。
            .withPassword("smart_mall_test_password");

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证空数据库可迁移到最新版本，重复迁移不会重复执行已应用版本。
    void emptyDatabaseUpgradesToLatestAndRepeatedRunIsIdempotent() throws SQLException {
        // 计算throughV2（Flyway）：`configuration().target(MigrationVersion.fromVersion("2")).load()`。
        Flyway throughV2 = configuration().target(MigrationVersion.fromVersion("2")).load();
        // 计算baselineResult（MigrateResult）：`throughV2.migrate()`。
        MigrateResult baselineResult = throughV2.migrate();
        // 开始校验实际结果 baselineResult.migrationsExecuted).isEqualTo(2)，后续链式断言给出期望。
        assertThat(baselineResult.migrationsExecuted).isEqualTo(2);

        // 计算throughV14（Flyway）：`configuration().target(MigrationVersion.fromVersion("14")).load()`。
        Flyway throughV14 = configuration().target(MigrationVersion.fromVersion("14")).load();
        // 计算upgradeResult（MigrateResult）：`throughV14.migrate()`。
        MigrateResult upgradeResult = throughV14.migrate();
        // 开始校验实际结果 upgradeResult.migrationsExecuted).isEqualTo(12)，后续链式断言给出期望。
        assertThat(upgradeResult.migrationsExecuted).isEqualTo(12);
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (Connection connection = DriverManager.getConnection(
                // 通过 `MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())` 完成当前依赖调用或数据转换。
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
                // 计算SQL语句对象（Statement）：`connection.createStatement()`。
                Statement statement = connection.createStatement()) {
            // 通过 `statement.executeUpdate("""` 完成当前依赖调用或数据转换。
            // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
            // 该语句涉及的数据表：sys_file_object。
            // INSERT：写入测试或初始化所需的记录，详细表达式见字符串。
            statement.executeUpdate("""
                    INSERT INTO sys_file_object (id, bucket, object_key, original_name, content_type,
                      size_bytes, sha256, biz_type, status, deleted_at)
                    VALUES
                      (915001, 'legacy-a', 'synthetic/snapshot.png', 'synthetic.png', 'image/png',
                       1, UNHEX(SHA2('synthetic',256)), 'PRODUCT_MEDIA', 'DELETED', UTC_TIMESTAMP(3)),
                      (915002, 'legacy-b', 'synthetic/snapshot.png', 'synthetic.png', 'image/png',
                       1, UNHEX(SHA2('synthetic',256)), 'PRODUCT_MEDIA', 'ACTIVE', NULL),
                      (915003, 'legacy-c', 'synthetic/snapshot.png', 'synthetic.png', 'image/png',
                       1, UNHEX(SHA2('synthetic',256)), 'PRODUCT_MEDIA', 'ACTIVE', NULL)
                    """);
        }
        // 计算throughV15（Flyway）：`configuration().target(MigrationVersion.fromVersion("15")).load()`。
        Flyway throughV15 = configuration().target(MigrationVersion.fromVersion("15")).load();
        // 开始校验实际结果 throughV15.migrate().migrationsExecuted).isEqualTo(1)，后续链式断言给出期望。
        assertThat(throughV15.migrate().migrationsExecuted).isEqualTo(1);
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (Connection connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
                // 计算SQL语句对象（Statement）：`connection.createStatement()`。
                Statement statement = connection.createStatement()) {
            // 通过 `statement.executeUpdate("""` 完成当前依赖调用或数据转换。
            // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
            // 该语句涉及的数据表：ai_chat_session。
            // INSERT：写入测试或初始化所需的记录，详细表达式见字符串。
            statement.executeUpdate("""
                    INSERT INTO ai_chat_session(id,session_no,guest_key_hash,title,status)
                    VALUES (916001,'01M5N000000000000000000016',UNHEX(SHA2('synthetic legacy',256)),'Legacy synthetic','ACTIVE')
                    """);
            // 通过 `statement.executeUpdate("""` 完成当前依赖调用或数据转换。
            // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
            // 该语句涉及的数据表：ai_chat_message。
            // INSERT：写入测试或初始化所需的记录，详细表达式见字符串。
            statement.executeUpdate("""
                    INSERT INTO ai_chat_message(id,message_no,session_id,sequence_no,sender_type,content,content_hash,status)
                    VALUES (916002,'01M5N000000000000000000017',916001,0,'USER','Legacy synthetic',UNHEX(SHA2('Legacy synthetic',256)),'COMPLETED')
                    """);
        }
        // 计算latest（Flyway）：`configuration().load()`。
        Flyway latest = configuration().load();
        // 开始校验实际结果 latest.migrate().migrationsExecuted).isEqualTo(7)，后续链式断言给出期望。
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(7);
        // 开始校验实际结果 latest.info().current().getVersion().getVersion()).isEqualTo("22")，后续链式断言给出期望。
        assertThat(latest.info().current().getVersion().getVersion()).isEqualTo("22");

        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (Connection connection=DriverManager.getConnection(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());Statement statement=connection.createStatement()){
            // 开始校验实际结果 queryInt(statement,"SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE(…，后续链式断言给出期望。
            assertThat(queryInt(statement,"SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='ops_product_index_rebuild' AND index_name='idx_product_rebuild_history' AND non_unique=1")).isEqualTo(2);
            // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
            try(var columns=statement.executeQuery("SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='ops_product_index_rebuild' AND index_name='idx_product_repair_product_history' AND non_unique=1")){
                // 开始校验实际结果 columns.next()).isTrue();assertThat(columns.getString(1)).isEqualTo("namespace,repair_product_id,id…，后续链式断言给出期望。
                assertThat(columns.next()).isTrue();assertThat(columns.getString(1)).isEqualTo("namespace,repair_product_id,id");
            }
        }
        // 计算repeatedResult（MigrateResult）：`latest.migrate()`。
        MigrateResult repeatedResult = latest.migrate();
        // 开始校验实际结果 repeatedResult.migrationsExecuted).isZero()，后续链式断言给出期望。
        assertThat(repeatedResult.migrationsExecuted).isZero();
        // 校验配置或输入；具体参数见本行。
        latest.validate();

        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (Connection connection = DriverManager.getConnection(
                        // 通过 `MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())` 完成当前依赖调用或数据转换。
                        MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
                // 计算SQL语句对象（Statement）：`connection.createStatement()`。
                Statement statement = connection.createStatement()) {
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.tables "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_type = 'BASE TABLE' "。
                            + "AND table_type = 'BASE TABLE' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name <> 'flyway_schema_history'"))。
                            + "AND table_name <> 'flyway_schema_history'"))
                    // 断言实际值等于期望值 81。
                    .isEqualTo(81);
            // 开始校验实际结果 queryInt(statement,"SELECT COUNT(*) FROM ai_guide_turn_commit")).isZero()，后续链式断言给出期望。
            assertThat(queryInt(statement,"SELECT COUNT(*) FROM ai_guide_turn_commit")).isZero();
            // 开始校验实际结果 queryInt(statement,"SELECT COUNT(*) FROM ai_chat_message WHERE id=916002 AND metadata_json IS NULL …，后续链式断言给出期望。
            assertThat(queryInt(statement,"SELECT COUNT(*) FROM ai_chat_message WHERE id=916002 AND metadata_json IS NULL AND content='Legacy synthetic'")).isEqualTo(1);
            // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
            // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
            // 该语句涉及的数据表：information_schema。
            // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
            // WHERE：限定有效记录及参数指定的范围，详细表达式见字符串。
            // ORDER BY：指定结果顺序，详细表达式见字符串。
            try (ResultSet columns = statement.executeQuery("""
                    SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics
                    WHERE table_schema=DATABASE() AND table_name='ai_guide_turn_commit' AND index_name='uk_guide_turn_request' AND non_unique=0
                    """)) {
                // 开始校验实际结果 columns.next()).isTrue()，后续链式断言给出期望。
                assertThat(columns.next()).isTrue();
                // 开始校验实际结果 columns.getString(1)).isEqualTo("session_id,owner_hash,request_id")，后续链式断言给出期望。
                assertThat(columns.getString(1)).isEqualTo("session_id,owner_hash,request_id");
            }
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            // 通过 `+ "WHERE table_schema = DATABASE() AND table_name = 'sys_file_object' "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() AND table_name = 'sys_file_object' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND index_name = 'idx_sys_file_object_object_deleted' AND non_unique = 1 "。
                            + "AND index_name = 'idx_sys_file_object_object_deleted' AND non_unique = 1 "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND sub_part IS NULL"))。
                            + "AND sub_part IS NULL"))
                    // 断言实际值等于期望值 3。
                    .isEqualTo(3);
            // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
            // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
            // 该语句涉及的数据表：information_schema。
            // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
            // WHERE：限定有效记录及参数指定的范围，详细表达式见字符串。
            // ORDER BY：指定结果顺序，详细表达式见字符串。
            try (ResultSet columns = statement.executeQuery("""
                    SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics
                    WHERE table_schema = DATABASE() AND table_name = 'sys_file_object'
                      AND index_name = 'idx_sys_file_object_object_deleted'
                    """)) {
                // 开始校验实际结果 columns.next()).isTrue()，后续链式断言给出期望。
                assertThat(columns.next()).isTrue();
                // 开始校验实际结果 columns.getString(1)).isEqualTo("object_key,deleted_at,id")，后续链式断言给出期望。
                assertThat(columns.getString(1)).isEqualTo("object_key,deleted_at,id");
            }
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM sys_file_object WHERE id IN (915001,915002,915003)"))
                    // 断言实际值等于期望值 3。
                    .isEqualTo(3);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT id FROM sys_file_object WHERE object_key = 'synthetic/snapshot.png' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND deleted_at IS NULL ORDER BY id LIMIT 1"))。
                            + "AND deleted_at IS NULL ORDER BY id LIMIT 1"))
                    // 断言实际值等于期望值 915002。
                    .isEqualTo(915002);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.columns "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND extra LIKE '%STORED GENERATED%'"))。
                            + "AND extra LIKE '%STORED GENERATED%'"))
                    // 断言数值不小于指定下界。
                    .isGreaterThanOrEqualTo(8);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.table_constraints "
                            // 通过 `+ "WHERE table_schema = DATABASE() AND constraint_type = 'CHECK'"))` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() AND constraint_type = 'CHECK'"))
                    // 断言数值严格大于指定边界。
                    .isGreaterThan(20);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'sys_user_address' "。
                            + "AND table_name = 'sys_user_address' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND index_name = 'uk_sys_user_address_default' "。
                            + "AND index_name = 'uk_sys_user_address_default' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND non_unique = 0"))。
                            + "AND non_unique = 0"))
                    // 断言实际值等于期望值 1。
                    .isEqualTo(1);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.check_constraints "
                            // 通过 `+ "WHERE constraint_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE constraint_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND constraint_name = 'ck_ops_maintenance_job_type' "。
                            + "AND constraint_name = 'ck_ops_maintenance_job_type' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND check_clause LIKE '%AUDIT_EXPORT%'"))。
                            + "AND check_clause LIKE '%AUDIT_EXPORT%'"))
                    // 断言实际值等于期望值 1。
                    .isEqualTo(1);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.columns "
                            // 通过 `+ "WHERE table_schema = DATABASE() AND table_name = 'ops_maintenance_job' "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() AND table_name = 'ops_maintenance_job' "
                            // 通过 `+ "AND column_name IN ('approved_by', 'approved_at', 'rejection_reason', "` 完成当前依赖调用或数据转换。
                            + "AND column_name IN ('approved_by', 'approved_at', 'rejection_reason', "
                            // 继续拼接当前表达式所需的文本或数值：+ "'result_expires_at', 'downloaded_at', 'worker_token')"))。
                            + "'result_expires_at', 'downloaded_at', 'worker_token')"))
                    // 断言实际值等于期望值 6。
                    .isEqualTo(6);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM sys_permission WHERE permission_code = 'audit:export'"))
                    // 断言实际值等于期望值 1。
                    .isEqualTo(1);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'sys_auth_session' "。
                            + "AND table_name = 'sys_auth_session' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND index_name = 'idx_sys_auth_session_family_status_created' "。
                            + "AND index_name = 'idx_sys_auth_session_family_status_created' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND non_unique = 1"))。
                            + "AND non_unique = 1"))
                    // 断言实际值等于期望值 3。
                    .isEqualTo(3);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'sys_auth_session' "。
                            + "AND table_name = 'sys_auth_session' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND index_name = 'uk_sys_auth_session_family'"))。
                            + "AND index_name = 'uk_sys_auth_session_family'"))
                    // 断言当前计数为零。
                    .isZero();
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.columns "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'mall_search_log' "。
                            + "AND table_name = 'mall_search_log' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND column_name = 'result_snapshot_json'"))。
                            + "AND column_name = 'result_snapshot_json'"))
                    // 断言实际值等于期望值 1。
                    .isEqualTo(1);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.columns "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'ops_index_job' "。
                            + "AND table_name = 'ops_index_job' "
                            // 通过 `+ "AND column_name IN ('lease_owner', 'lease_until', 'heartbeat_at')"))` 完成当前依赖调用或数据转换。
                            + "AND column_name IN ('lease_owner', 'lease_until', 'heartbeat_at')"))
                    // 断言实际值等于期望值 3。
                    .isEqualTo(3);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'ops_index_job' "。
                            + "AND table_name = 'ops_index_job' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND index_name = 'idx_ops_index_job_claim'"))。
                            + "AND index_name = 'idx_ops_index_job_claim'"))
                    // 断言实际值等于期望值 4。
                    .isEqualTo(4);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.columns "
                            // 通过 `+ "WHERE table_schema = DATABASE() AND table_name = 'ops_outbox_event' "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() AND table_name = 'ops_outbox_event' "
                            // 通过 `+ "AND column_name IN ('lease_owner', 'lease_token', 'lease_until', 'heartbeat_at') "` 完成当前依赖调用或数据转换。
                            + "AND column_name IN ('lease_owner', 'lease_token', 'lease_until', 'heartbeat_at') "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND is_nullable = 'YES'"))。
                            + "AND is_nullable = 'YES'"))
                    // 断言实际值等于期望值 4。
                    .isEqualTo(4);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            // 通过 `+ "WHERE table_schema = DATABASE() AND table_name = 'ops_outbox_event' "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() AND table_name = 'ops_outbox_event' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND index_name = 'idx_ops_outbox_product_claim'"))。
                            + "AND index_name = 'idx_ops_outbox_product_claim'"))
                    // 断言实际值等于期望值 5。
                    .isEqualTo(5);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.columns "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'sys_user' "。
                            + "AND table_name = 'sys_user' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND column_name = 'failed_login_window_started_at' "。
                            + "AND column_name = 'failed_login_window_started_at' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND is_nullable = 'YES' "。
                            + "AND is_nullable = 'YES' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND datetime_precision = 3"))。
                            + "AND datetime_precision = 3"))
                    // 断言实际值等于期望值 1。
                    .isEqualTo(1);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.columns "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'mall_inventory_log' "。
                            + "AND table_name = 'mall_inventory_log' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND column_name IN "。
                            + "AND column_name IN "
                            // 继续拼接当前表达式所需的文本或数值：+ "('request_hash', 'before_version', 'after_version')"))。
                            + "('request_hash', 'before_version', 'after_version')"))
                    // 断言实际值等于期望值 3。
                    .isEqualTo(3);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.table_constraints "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'mall_inventory_log' "。
                            + "AND table_name = 'mall_inventory_log' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND constraint_name = "。
                            + "AND constraint_name = "
                            // 继续拼接当前表达式所需的文本或数值：+ "'ck_mall_inventory_log_adjustment_replay' "。
                            + "'ck_mall_inventory_log_adjustment_replay' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND constraint_type = 'CHECK'"))。
                            + "AND constraint_type = 'CHECK'"))
                    // 断言实际值等于期望值 1。
                    .isEqualTo(1);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.columns "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'ai_knowledge_version' "。
                            + "AND table_name = 'ai_knowledge_version' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND column_name = 'file_id' AND is_nullable = 'YES'"))。
                            + "AND column_name = 'file_id' AND is_nullable = 'YES'"))
                    // 断言实际值等于期望值 1。
                    .isEqualTo(1);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.columns "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'ai_knowledge_version' "。
                            + "AND table_name = 'ai_knowledge_version' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND column_name = 'inline_content' "。
                            + "AND column_name = 'inline_content' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND data_type = 'mediumtext' AND is_nullable = 'YES'"))。
                            + "AND data_type = 'mediumtext' AND is_nullable = 'YES'"))
                    // 断言实际值等于期望值 1。
                    .isEqualTo(1);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM information_schema.table_constraints "
                            // 通过 `+ "WHERE table_schema = DATABASE() "` 完成当前依赖调用或数据转换。
                            + "WHERE table_schema = DATABASE() "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND table_name = 'ai_knowledge_version' "。
                            + "AND table_name = 'ai_knowledge_version' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND constraint_name = 'ck_ai_knowledge_version_content_origin' "。
                            + "AND constraint_name = 'ck_ai_knowledge_version_content_origin' "
                            // 继续拼接当前表达式所需的文本或数值：+ "AND constraint_type = 'CHECK'"))。
                            + "AND constraint_type = 'CHECK'"))
                    // 断言实际值等于期望值 1。
                    .isEqualTo(1);
            // 开始校验实际结果 queryInt(statement, "SELECT COUNT(*) FROM sys_dict_type")).isEqualTo(67)，后续链式断言给出期望。
            assertThat(queryInt(statement, "SELECT COUNT(*) FROM sys_dict_type")).isEqualTo(67);
            // 开始校验实际结果 queryInt(statement, "SELECT COUNT(*) FROM sys_dict_item")).isEqualTo(279)，后续链式断言给出期望。
            assertThat(queryInt(statement, "SELECT COUNT(*) FROM sys_dict_item")).isEqualTo(279);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM sys_permission "
                            // 继续拼接当前表达式所需的文本或数值：+ "WHERE permission_code = 'order:pay-own'"))。
                            + "WHERE permission_code = 'order:pay-own'"))
                    // 断言实际值等于期望值 1。
                    .isEqualTo(1);
            // 开始校验实际结果 queryInt(statement,，后续链式断言给出期望。
            assertThat(queryInt(statement,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "SELECT COUNT(*) FROM sys_role_permission rp "
                            // 继续拼接当前表达式所需的文本或数值：+ "JOIN sys_role r ON r.id = rp.role_id "。
                            + "JOIN sys_role r ON r.id = rp.role_id "
                            // 继续拼接当前表达式所需的文本或数值：+ "JOIN sys_permission p ON p.id = rp.permission_id "。
                            + "JOIN sys_permission p ON p.id = rp.permission_id "
                            // 继续拼接当前表达式所需的文本或数值：+ "WHERE p.permission_code = 'order:pay-own' "。
                            + "WHERE p.permission_code = 'order:pay-own' "
                            // 通过 `+ "AND r.role_code IN ('CUSTOMER', 'PLATFORM_ADMIN')"))` 完成当前依赖调用或数据转换。
                            + "AND r.role_code IN ('CUSTOMER', 'PLATFORM_ADMIN')"))
                    // 断言实际值等于期望值 2。
                    .isEqualTo(2);
        }
    }

    // 创建当前测试数据库使用的 Flyway 配置。
    private org.flywaydb.core.api.configuration.FluentConfiguration configuration() {
        // 返回 `Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()).locations("classp…`，作为当前方法的处理结果。
        return Flyway.configure()
                // 通过 `.dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())` 配置或转换当前链中的结果。
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 通过 `.locations("classpath:db/migration")` 配置或转换当前链中的结果。
                .locations("classpath:db/migration")
                // 通过 `.placeholderReplacement(false)` 配置或转换当前链中的结果。
                .placeholderReplacement(false)
                // 通过 `.baselineOnMigrate(false)` 配置或转换当前链中的结果。
                .baselineOnMigrate(false)
                // 通过 `.cleanDisabled(true)` 配置或转换当前链中的结果。
                .cleanDisabled(true)
                // 通过 `.validateMigrationNaming(true)` 配置或转换当前链中的结果。
                .validateMigrationNaming(true);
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
}
