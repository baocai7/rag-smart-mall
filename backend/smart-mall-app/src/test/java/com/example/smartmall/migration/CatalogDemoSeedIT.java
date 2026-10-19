package com.example.smartmall.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HexFormat;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class CatalogDemoSeedIT {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_catalog_demo_seed_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @Test
    void catalogSeedIsRepeatableAndMatchesRepositoryAssets() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration")
                .placeholderReplacement(false)
                .cleanDisabled(true)
                .load();
        flyway.migrate();

        Path seed = locateFromBackend("deploy/seed/catalog-demo.sql");
        load(seed);
        SeedSnapshot first = snapshot();
        load(seed);
        SeedSnapshot second = snapshot();

        assertThat(second).isEqualTo(first);
        assertThat(second).isEqualTo(new SeedSnapshot(12, 9, 4, 25, 24, 1, 12, 9, 25, 1, 10));
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("12");
        assertThat(flyway.migrate().migrationsExecuted).isZero();

        verifyFileMetadata(locateFromRepository("mall-ui-prototype/assets/products"));
    }

    private void load(Path seed) throws Exception {
        try (Connection connection = connection();
                Statement statement = connection.createStatement()) {
            statement.execute("SET @demo_bucket = 'smart-mall-demo-seed-it'");
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(seed));
        }
    }

    private SeedSnapshot snapshot() throws SQLException {
        try (Connection connection = connection();
                Statement statement = connection.createStatement()) {
            return new SeedSnapshot(
                    queryInt(statement, "SELECT COUNT(*) FROM mall_product WHERE product_no LIKE 'DEMO-SPU-%'"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_product WHERE product_no LIKE 'DEMO-SPU-%' AND status = 'ON_SALE'"),
                    queryInt(statement, "SELECT COUNT(DISTINCT status) FROM mall_product WHERE product_no LIKE 'DEMO-SPU-%'"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_sku WHERE sku_code LIKE 'DEMO-%'"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_sku WHERE sku_code LIKE 'DEMO-%' AND status = 'ENABLED'"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_sku WHERE sku_code LIKE 'DEMO-%' AND status = 'DISABLED'"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_product_media WHERE id BETWEEN 88040001 AND 88040012 AND is_main = 1"),
                    queryInt(statement, "SELECT COUNT(*) FROM sys_file_object WHERE id BETWEEN 88030001 AND 88030009 AND status = 'ACTIVE'"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_inventory WHERE id BETWEEN 88060001 AND 88060025"),
                    queryInt(statement, "SELECT COUNT(*) FROM mall_inventory WHERE id BETWEEN 88060001 AND 88060025 AND available_qty = 0"),
                    queryInt(statement, "SELECT COUNT(*) FROM ops_outbox_event WHERE id BETWEEN 88070001 AND 88070010 AND status = 'NEW'"));
        }
    }

    private void verifyFileMetadata(Path assetDirectory) throws Exception {
        try (Connection connection = connection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("""
                        SELECT original_name, size_bytes, LOWER(HEX(sha256)) AS sha256_hex
                        FROM sys_file_object
                        WHERE id BETWEEN 88030001 AND 88030009
                        ORDER BY id
                        """)) {
            int count = 0;
            while (rows.next()) {
                Path asset = assetDirectory.resolve(rows.getString("original_name"));
                assertThat(asset).isRegularFile();
                assertThat(rows.getLong("size_bytes")).isEqualTo(Files.size(asset));
                String actualHash = HexFormat.of().formatHex(
                        MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(asset)));
                assertThat(rows.getString("sha256_hex")).isEqualTo(actualHash);
                count++;
            }
            assertThat(count).isEqualTo(9);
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

    private Path locateFromRepository(String relativePath) {
        Path backend = locateFromBackend(".");
        return backend.resolve("../").resolve(relativePath).normalize();
    }

    private int queryInt(Statement statement, String sql) throws SQLException {
        try (ResultSet result = statement.executeQuery(sql)) {
            assertThat(result.next()).isTrue();
            return result.getInt(1);
        }
    }

    private record SeedSnapshot(
            int products,
            int onSaleProducts,
            int productStatuses,
            int skus,
            int enabledSkus,
            int disabledSkus,
            int mainMedia,
            int files,
            int inventoryRows,
            int outOfStockRows,
            int outboxEvents) {
    }
}
