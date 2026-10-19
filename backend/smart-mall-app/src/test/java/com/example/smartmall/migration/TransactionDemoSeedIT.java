package com.example.smartmall.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class TransactionDemoSeedIT {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_transaction_demo_seed_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @Test
    void transactionSeedIsRepeatableAndCoversCoreOrderStates() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration")
                .placeholderReplacement(false)
                .cleanDisabled(true)
                .load();
        flyway.migrate();

        Path backend = locateFromBackend(".");
        load(backend.resolve("deploy/seed/catalog-demo.sql"));
        load(backend.resolve("deploy/seed/transaction-demo.sql"));
        Snapshot first = snapshot();
        load(backend.resolve("deploy/seed/transaction-demo.sql"));
        Snapshot second = snapshot();

        assertThat(second).isEqualTo(first);
        assertThat(second).isEqualTo(new Snapshot(1, 1, 1, 2, 6, 6, 6, 6, 6, 1, 2, 6));
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("12");
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    private void load(Path seed) throws Exception {
        assertThat(seed).isRegularFile();
        try (Connection connection = connection()) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(seed));
        }
    }

    private Snapshot snapshot() throws SQLException {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            return new Snapshot(
                    queryInt(statement, "SELECT COUNT(*) FROM sys_user WHERE id = 88000001"),
                    queryInt(statement, "SELECT COUNT(*) FROM sys_user_address WHERE id = 880010001"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_cart WHERE id = 880020001 AND status = 'ACTIVE'"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_cart_item WHERE cart_id = 880020001"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_order WHERE order_no LIKE 'DEMO-ORDER-%'"),
                    queryInt(statement, "SELECT COUNT(DISTINCT status) FROM mall_order WHERE order_no LIKE 'DEMO-ORDER-%'"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_order_item WHERE order_id BETWEEN 880030001 AND 880030006"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_payment WHERE payment_no LIKE 'DEMO-PAY-%'"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_order_status_log WHERE order_id BETWEEN 880030001 AND 880030006"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_inventory_log WHERE id = 880080001"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_shipment WHERE shipment_no LIKE 'DEMO-SHIP-%'"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_shipment_event WHERE id BETWEEN 880100001 AND 880100006"));
        }
    }

    private Connection connection() throws SQLException {
        return DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
    }

    private Path locateFromBackend(String relativePath) {
        Path workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path fromModule = workingDirectory.resolve("../").resolve(relativePath).normalize();
        Path fromBackend = workingDirectory.resolve(relativePath).normalize();
        return Files.exists(fromModule) ? fromModule : fromBackend;
    }

    private int queryInt(Statement statement, String sql) throws SQLException {
        try (ResultSet result = statement.executeQuery(sql)) {
            assertThat(result.next()).isTrue();
            return result.getInt(1);
        }
    }

    private record Snapshot(
            int users,
            int addresses,
            int carts,
            int cartItems,
            int orders,
            int orderStatuses,
            int orderItems,
            int payments,
            int statusLogs,
            int inventoryLogs,
            int shipments,
            int shipmentEvents) {
    }
}
