package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.knowledge.domain.KnowledgeSourcePage;
import com.example.smartmall.knowledge.domain.KnowledgeSourceQuery;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeSourceRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class KnowledgeSourceRepositoryIT {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_knowledge_source_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    private static JdbcKnowledgeSourceRepository repository;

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
        load(backend.resolve("deploy/seed/catalog-demo.sql"));
        load(backend.resolve("deploy/seed/knowledge-demo.sql"));
        repository = new JdbcKnowledgeSourceRepository(new JdbcTemplate(
                new org.springframework.jdbc.datasource.DriverManagerDataSource(
                        MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())));
    }

    @AfterEach
    void restoreSource() throws Exception {
        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            connection.createStatement().executeUpdate(
                    "UPDATE ai_knowledge_source SET deleted_at = NULL WHERE id = 88041001");
        }
    }

    @Test
    void returnsVersionSummaryAndActiveVersionForSource() {
        KnowledgeSourcePage page = repository.findPage(
                new KnowledgeSourceQuery(null, "ENABLED", 1, 20));

        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items()).hasSize(1);
        assertThat(page.items().getFirst().sourceCode()).isEqualTo("DEMO-KNOWLEDGE-HEADPHONES");
        assertThat(page.items().getFirst().versionCount()).isEqualTo(2);
        assertThat(page.items().getFirst().activeVersionNo()).isEqualTo(2);
    }

    @Test
    void filtersByProductAndKeepsDeletedSourcesOutOfResults() throws Exception {
        KnowledgeSourcePage filtered = repository.findPage(
                new KnowledgeSourceQuery(88010001L, null, 1, 20));
        assertThat(filtered.total()).isEqualTo(1);

        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            connection.createStatement().executeUpdate(
                    "UPDATE ai_knowledge_source SET deleted_at = CURRENT_TIMESTAMP(3) "
                            + "WHERE id = 88041001");
        }
        KnowledgeSourcePage afterDelete = repository.findPage(
                new KnowledgeSourceQuery(null, null, 1, 20));
        assertThat(afterDelete.total()).isZero();
    }

    private static void load(Path seed) throws Exception {
        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(seed));
        }
    }

    private static Path locateFromBackend(String relativePath) {
        Path workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path fromModule = workingDirectory.resolve("../").resolve(relativePath).normalize();
        Path fromBackend = workingDirectory.resolve(relativePath).normalize();
        return Files.exists(fromModule) ? fromModule : fromBackend;
    }
}
