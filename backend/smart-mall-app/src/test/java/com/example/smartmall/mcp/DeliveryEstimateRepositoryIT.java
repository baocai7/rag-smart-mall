package com.example.smartmall.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.mcp.infrastructure.JdbcDeliveryEstimateRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class DeliveryEstimateRepositoryIT {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_delivery_estimate_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    private static JdbcDeliveryEstimateRepository repository;

    @BeforeAll
    static void migrateAndSeed() throws Exception {
        Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration")
                .placeholderReplacement(false)
                .cleanDisabled(true)
                .load()
                .migrate();
        Path backend = locateFromBackend(".");
        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            ScriptUtils.executeSqlScript(connection,
                    new FileSystemResource(backend.resolve("deploy/seed/catalog-demo.sql")));
        }
        repository = new JdbcDeliveryEstimateRepository(new JdbcTemplate(
                new org.springframework.jdbc.datasource.DriverManagerDataSource(
                        MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())));
    }

    @Test
    void onlyOnSaleEnabledSkuWithStockInRegionIsServiceable() {
        assertThat(repository.hasAvailableSkuInRegion("310000", 88020001)).isTrue();
        assertThat(repository.hasAvailableSkuInRegion("310000", 88020003)).isFalse();
        assertThat(repository.hasAvailableSkuInRegion("440000", 88020001)).isFalse();
    }

    private static Path locateFromBackend(String relativePath) {
        Path workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path fromModule = workingDirectory.resolve("../").resolve(relativePath).normalize();
        Path fromBackend = workingDirectory.resolve(relativePath).normalize();
        return Files.exists(fromModule) ? fromModule : fromBackend;
    }
}
