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
class RagObservabilityDemoSeedIT {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_rag_observability_demo_seed_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @Test
    void observabilitySeedIsRepeatableAndCoversCitationsHitsAndGoldenCases() throws Exception {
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
        load(backend.resolve("deploy/seed/rag-observability-demo.sql"));
        Snapshot first = snapshot();
        load(backend.resolve("deploy/seed/rag-observability-demo.sql"));
        Snapshot second = snapshot();

        assertThat(second).isEqualTo(first);
        assertThat(second).isEqualTo(new Snapshot(1, 2, 1, 3, 1, 2, 1));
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
                    queryInt(statement, "SELECT COUNT(*) FROM ai_chat_session WHERE id = 88051001"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_chat_message WHERE session_id = 88051001"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_trace WHERE id = 88053001"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_retrieval_hit WHERE trace_pk = 88053001"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_message_citation WHERE message_id = 88052002"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_eval_case WHERE dataset_id = 88056001"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_eval_case_source WHERE case_id = 88057001"));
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

    private record Snapshot(int sessions, int messages, int traces, int hits,
                            int citations, int evalCases, int evalSources) {
    }
}
