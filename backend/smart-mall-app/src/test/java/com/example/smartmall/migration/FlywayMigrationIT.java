package com.example.smartmall.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class FlywayMigrationIT {

    private static final DockerImageName MYSQL_IMAGE = DockerImageName.parse("mysql:8.0.36");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("smart_mall_migration_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @Test
    void emptyDatabaseUpgradesToLatestAndRepeatedRunIsIdempotent() throws SQLException {
        Flyway throughV2 = configuration().target(MigrationVersion.fromVersion("2")).load();
        MigrateResult baselineResult = throughV2.migrate();
        assertThat(baselineResult.migrationsExecuted).isEqualTo(2);

        Flyway throughV14 = configuration().target(MigrationVersion.fromVersion("14")).load();
        MigrateResult upgradeResult = throughV14.migrate();
        assertThat(upgradeResult.migrationsExecuted).isEqualTo(12);
        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
                Statement statement = connection.createStatement()) {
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
        Flyway throughV15 = configuration().target(MigrationVersion.fromVersion("15")).load();
        assertThat(throughV15.migrate().migrationsExecuted).isEqualTo(1);
        try (Connection connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
                Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO ai_chat_session(id,session_no,guest_key_hash,title,status)
                    VALUES (916001,'01M5N000000000000000000016',UNHEX(SHA2('synthetic legacy',256)),'Legacy synthetic','ACTIVE')
                    """);
            statement.executeUpdate("""
                    INSERT INTO ai_chat_message(id,message_no,session_id,sequence_no,sender_type,content,content_hash,status)
                    VALUES (916002,'01M5N000000000000000000017',916001,0,'USER','Legacy synthetic',UNHEX(SHA2('Legacy synthetic',256)),'COMPLETED')
                    """);
        }
        Flyway latest = configuration().load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(7);
        assertThat(latest.info().current().getVersion().getVersion()).isEqualTo("22");

        try (Connection connection=DriverManager.getConnection(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());Statement statement=connection.createStatement()){
            assertThat(queryInt(statement,"SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='ops_product_index_rebuild' AND index_name='idx_product_rebuild_history' AND non_unique=1")).isEqualTo(2);
            try(var columns=statement.executeQuery("SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='ops_product_index_rebuild' AND index_name='idx_product_repair_product_history' AND non_unique=1")){
                assertThat(columns.next()).isTrue();assertThat(columns.getString(1)).isEqualTo("namespace,repair_product_id,id");
            }
        }
        MigrateResult repeatedResult = latest.migrate();
        assertThat(repeatedResult.migrationsExecuted).isZero();
        latest.validate();

        try (Connection connection = DriverManager.getConnection(
                        MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
                Statement statement = connection.createStatement()) {
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.tables "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_type = 'BASE TABLE' "
                            + "AND table_name <> 'flyway_schema_history'"))
                    .isEqualTo(81);
            assertThat(queryInt(statement,"SELECT COUNT(*) FROM ai_guide_turn_commit")).isZero();
            assertThat(queryInt(statement,"SELECT COUNT(*) FROM ai_chat_message WHERE id=916002 AND metadata_json IS NULL AND content='Legacy synthetic'")).isEqualTo(1);
            try (ResultSet columns = statement.executeQuery("""
                    SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics
                    WHERE table_schema=DATABASE() AND table_name='ai_guide_turn_commit' AND index_name='uk_guide_turn_request' AND non_unique=0
                    """)) {
                assertThat(columns.next()).isTrue();
                assertThat(columns.getString(1)).isEqualTo("session_id,owner_hash,request_id");
            }
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            + "WHERE table_schema = DATABASE() AND table_name = 'sys_file_object' "
                            + "AND index_name = 'idx_sys_file_object_object_deleted' AND non_unique = 1 "
                            + "AND sub_part IS NULL"))
                    .isEqualTo(3);
            try (ResultSet columns = statement.executeQuery("""
                    SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics
                    WHERE table_schema = DATABASE() AND table_name = 'sys_file_object'
                      AND index_name = 'idx_sys_file_object_object_deleted'
                    """)) {
                assertThat(columns.next()).isTrue();
                assertThat(columns.getString(1)).isEqualTo("object_key,deleted_at,id");
            }
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM sys_file_object WHERE id IN (915001,915002,915003)"))
                    .isEqualTo(3);
            assertThat(queryInt(statement,
                    "SELECT id FROM sys_file_object WHERE object_key = 'synthetic/snapshot.png' "
                            + "AND deleted_at IS NULL ORDER BY id LIMIT 1"))
                    .isEqualTo(915002);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() "
                            + "AND extra LIKE '%STORED GENERATED%'"))
                    .isGreaterThanOrEqualTo(8);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.table_constraints "
                            + "WHERE table_schema = DATABASE() AND constraint_type = 'CHECK'"))
                    .isGreaterThan(20);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'sys_user_address' "
                            + "AND index_name = 'uk_sys_user_address_default' "
                            + "AND non_unique = 0"))
                    .isEqualTo(1);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.check_constraints "
                            + "WHERE constraint_schema = DATABASE() "
                            + "AND constraint_name = 'ck_ops_maintenance_job_type' "
                            + "AND check_clause LIKE '%AUDIT_EXPORT%'"))
                    .isEqualTo(1);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() AND table_name = 'ops_maintenance_job' "
                            + "AND column_name IN ('approved_by', 'approved_at', 'rejection_reason', "
                            + "'result_expires_at', 'downloaded_at', 'worker_token')"))
                    .isEqualTo(6);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM sys_permission WHERE permission_code = 'audit:export'"))
                    .isEqualTo(1);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'sys_auth_session' "
                            + "AND index_name = 'idx_sys_auth_session_family_status_created' "
                            + "AND non_unique = 1"))
                    .isEqualTo(3);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'sys_auth_session' "
                            + "AND index_name = 'uk_sys_auth_session_family'"))
                    .isZero();
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'mall_search_log' "
                            + "AND column_name = 'result_snapshot_json'"))
                    .isEqualTo(1);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'ops_index_job' "
                            + "AND column_name IN ('lease_owner', 'lease_until', 'heartbeat_at')"))
                    .isEqualTo(3);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'ops_index_job' "
                            + "AND index_name = 'idx_ops_index_job_claim'"))
                    .isEqualTo(4);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() AND table_name = 'ops_outbox_event' "
                            + "AND column_name IN ('lease_owner', 'lease_token', 'lease_until', 'heartbeat_at') "
                            + "AND is_nullable = 'YES'"))
                    .isEqualTo(4);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            + "WHERE table_schema = DATABASE() AND table_name = 'ops_outbox_event' "
                            + "AND index_name = 'idx_ops_outbox_product_claim'"))
                    .isEqualTo(5);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'sys_user' "
                            + "AND column_name = 'failed_login_window_started_at' "
                            + "AND is_nullable = 'YES' "
                            + "AND datetime_precision = 3"))
                    .isEqualTo(1);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'mall_inventory_log' "
                            + "AND column_name IN "
                            + "('request_hash', 'before_version', 'after_version')"))
                    .isEqualTo(3);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.table_constraints "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'mall_inventory_log' "
                            + "AND constraint_name = "
                            + "'ck_mall_inventory_log_adjustment_replay' "
                            + "AND constraint_type = 'CHECK'"))
                    .isEqualTo(1);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'ai_knowledge_version' "
                            + "AND column_name = 'file_id' AND is_nullable = 'YES'"))
                    .isEqualTo(1);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'ai_knowledge_version' "
                            + "AND column_name = 'inline_content' "
                            + "AND data_type = 'mediumtext' AND is_nullable = 'YES'"))
                    .isEqualTo(1);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM information_schema.table_constraints "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'ai_knowledge_version' "
                            + "AND constraint_name = 'ck_ai_knowledge_version_content_origin' "
                            + "AND constraint_type = 'CHECK'"))
                    .isEqualTo(1);
            assertThat(queryInt(statement, "SELECT COUNT(*) FROM sys_dict_type")).isEqualTo(67);
            assertThat(queryInt(statement, "SELECT COUNT(*) FROM sys_dict_item")).isEqualTo(279);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM sys_permission "
                            + "WHERE permission_code = 'order:pay-own'"))
                    .isEqualTo(1);
            assertThat(queryInt(statement,
                    "SELECT COUNT(*) FROM sys_role_permission rp "
                            + "JOIN sys_role r ON r.id = rp.role_id "
                            + "JOIN sys_permission p ON p.id = rp.permission_id "
                            + "WHERE p.permission_code = 'order:pay-own' "
                            + "AND r.role_code IN ('CUSTOMER', 'PLATFORM_ADMIN')"))
                    .isEqualTo(2);
        }
    }

    private org.flywaydb.core.api.configuration.FluentConfiguration configuration() {
        return Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration")
                .placeholderReplacement(false)
                .baselineOnMigrate(false)
                .cleanDisabled(true)
                .validateMigrationNaming(true);
    }

    private int queryInt(Statement statement, String sql) throws SQLException {
        try (ResultSet result = statement.executeQuery(sql)) {
            assertThat(result.next()).isTrue();
            return result.getInt(1);
        }
    }
}
