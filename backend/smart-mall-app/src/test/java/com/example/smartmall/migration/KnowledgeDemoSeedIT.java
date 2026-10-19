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
class KnowledgeDemoSeedIT {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_knowledge_demo_seed_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @Test
    void knowledgeSeedIsRepeatableAndCoversFailedAndActiveVersions() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration")
                .placeholderReplacement(false)
                .cleanDisabled(true)
                .load();
        flyway.migrate();

        Path backend = locateFromBackend(".");
        load(backend.resolve("deploy/seed/catalog-demo.sql"));
        load(backend.resolve("deploy/seed/knowledge-demo.sql"));
        Snapshot first = snapshot();
        load(backend.resolve("deploy/seed/knowledge-demo.sql"));
        Snapshot second = snapshot();

        assertThat(second).isEqualTo(first);
        assertThat(second).isEqualTo(new Snapshot(2, 1, 2, 2, 1, 1));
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
                    queryInt(statement, "SELECT COUNT(*) FROM sys_file_object WHERE id BETWEEN 88031001 AND 88031002"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_knowledge_source WHERE source_code = 'DEMO-KNOWLEDGE-HEADPHONES'"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id = 88041001"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id = 88042002"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_faq WHERE faq_code = 'DEMO-FAQ-HEADPHONES-001'"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_faq_version WHERE faq_id = 88044001 AND status = 'ACTIVE'") );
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

    private record Snapshot(int files, int sources, int versions, int chunks, int faqs, int activeFaqVersions) {
    }
}
