package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.knowledge.application.KnowledgeRetrievalScopePort;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeRetrievalScopeRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Verifies that MySQL, not an ES alias alone, owns ACTIVE retrieval eligibility. */
@Testcontainers
class KnowledgeRetrievalScopeRepositoryIT {

    private static final long SOURCE_ID = 88041001L;
    private static final long ACTIVE_VERSION_ID = 88042002L;
    private static JdbcTemplate jdbc;
    private static KnowledgeRetrievalScopePort repository;

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("smart_mall_knowledge_scope_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @BeforeAll
    static void migrateAndSeed() throws Exception {
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true)
                .load().migrate();
        Path backend = locateBackend();
        load(backend.resolve("deploy/seed/catalog-demo.sql"));
        load(backend.resolve("deploy/seed/knowledge-demo.sql"));
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()));
        repository = new JdbcKnowledgeRetrievalScopeRepository(jdbc);
    }

    @BeforeEach
    void restoreActiveIndexedFixture() {
        jdbc.update("UPDATE ai_knowledge_source SET status = 'ENABLED' WHERE id = ?", SOURCE_ID);
        jdbc.update("UPDATE ai_knowledge_version SET status = 'ACTIVE', chunk_count = 2 WHERE id = ?",
                ACTIVE_VERSION_ID);
        jdbc.update("UPDATE ai_knowledge_chunk SET status = 'INDEXED' WHERE knowledge_version_id = ?",
                ACTIVE_VERSION_ID);
    }

    @Test
    void includesOnlyEnabledActiveVersionsWithCompleteIndexedChunkRegistration() {
        assertThat(repository.findVerifiedActiveVersionIds(null, null, 100))
                .containsExactly(Long.toString(ACTIVE_VERSION_ID));
    }

    @Test
    void rejectsDisabledSourcesAndInactiveVersions() {
        jdbc.update("UPDATE ai_knowledge_source SET status = 'DISABLED' WHERE id = ?", SOURCE_ID);
        assertThat(repository.findVerifiedActiveVersionIds(null, null, 100)).isEmpty();

        jdbc.update("UPDATE ai_knowledge_source SET status = 'ENABLED' WHERE id = ?", SOURCE_ID);
        jdbc.update("UPDATE ai_knowledge_version SET status = 'DISABLED' WHERE id = ?", ACTIVE_VERSION_ID);
        assertThat(repository.findVerifiedActiveVersionIds(null, null, 100)).isEmpty();
    }

    @Test
    void rejectsVersionWhenAnyChunkIsMissingOrNotIndexed() {
        jdbc.update("UPDATE ai_knowledge_chunk SET status = 'DELETED' "
                + "WHERE knowledge_version_id = ? AND chunk_no = 2", ACTIVE_VERSION_ID);
        assertThat(repository.findVerifiedActiveVersionIds(null, null, 100)).isEmpty();

        jdbc.update("UPDATE ai_knowledge_chunk SET status = 'INDEXED' "
                + "WHERE knowledge_version_id = ?", ACTIVE_VERSION_ID);
        jdbc.update("UPDATE ai_knowledge_version SET chunk_count = 3 WHERE id = ?", ACTIVE_VERSION_ID);
        assertThat(repository.findVerifiedActiveVersionIds(null, null, 100)).isEmpty();
    }

    @Test
    void productContextIncludesGlobalAndMatchingSourcesButNoOtherProducts() {
        assertThat(repository.findVerifiedActiveVersionIds(null, "88010001", 100))
                .containsExactly(Long.toString(ACTIVE_VERSION_ID));
        assertThat(repository.findVerifiedActiveVersionIds(null, "88010002", 100)).isEmpty();
        assertThat(repository.findVerifiedActiveVersionIds(Long.toString(SOURCE_ID), null, 100))
                .containsExactly(Long.toString(ACTIVE_VERSION_ID));
    }

    private static void load(Path seed) throws Exception {
        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(seed));
        }
    }

    private static Path locateBackend() {
        Path workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path fromModule = workingDirectory.resolve("../").normalize();
        return Files.exists(fromModule.resolve("deploy/seed/knowledge-demo.sql")) ? fromModule : workingDirectory;
    }
}
