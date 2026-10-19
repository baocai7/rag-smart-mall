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
class RagEvaluationRunDemoSeedIT {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_rag_evaluation_demo_seed_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @Test
    void evaluationRunSeedIsRepeatableAndFreezesBothGoldenOutcomes() throws Exception {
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
        load(backend.resolve("deploy/seed/rag-evaluation-run-demo.sql"));
        Snapshot first = snapshot();
        load(backend.resolve("deploy/seed/rag-evaluation-run-demo.sql"));
        Snapshot second = snapshot();

        assertThat(second).isEqualTo(first);
        assertThat(second).isEqualTo(new Snapshot(1, 2, 1, 1, 1));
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
                    queryInt(statement, "SELECT COUNT(*) FROM ai_eval_run WHERE id = 88058001 AND status = 'SUCCEEDED'"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_eval_result WHERE run_id = 88058001"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_eval_result WHERE id = 88059001 AND citation_correct = 1"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_eval_result WHERE id = 88059002 AND refusal_correct = 1"),
                    queryInt(statement, "SELECT COUNT(*) FROM ai_eval_result WHERE id = 88059002 AND trace_pk IS NULL"));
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

    private record Snapshot(int runs, int results, int citedAnswer, int refusedAnswer, int refusalWithoutTrace) {
    }
}
