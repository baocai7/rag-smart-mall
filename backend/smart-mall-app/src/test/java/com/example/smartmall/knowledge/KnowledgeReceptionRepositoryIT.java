package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobWriteRepository;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionWriteRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.HexFormat;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class KnowledgeReceptionRepositoryIT {

    private static final long VERSION_ID = 88142003L;
    private static final long JOB_ID = 88146003L;
    private static final long USER_ID = 88000001L;
    private static final long SOURCE_ID = 88041001L;
    private static JdbcKnowledgeVersionWriteRepository versions;
    private static JdbcKnowledgeIndexJobWriteRepository jobs;
    private static JdbcTemplate jdbc;

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_knowledge_reception_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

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
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()));
        versions = new JdbcKnowledgeVersionWriteRepository(jdbc);
        jobs = new JdbcKnowledgeIndexJobWriteRepository(jdbc);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM ops_index_job WHERE id = ?", JOB_ID);
        jdbc.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
    }

    @Test
    void registersUploadedVersionAndPendingIndexJobWithDatabaseFacts() {
        assertThat(versions.sourceAvailable(SOURCE_ID)).isTrue();
        assertThat(versions.contentHashExists(SOURCE_ID, HexFormat.of().parseHex(
                "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff")))
                .isFalse();
        int nextVersion = versions.nextVersionNo(SOURCE_ID);
        byte[] contentHash = HexFormat.of().parseHex(
                "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff");
        versions.insert(VERSION_ID, SOURCE_ID, nextVersion, 88031001L, contentHash);
        assertThat(versions.contentHashExists(SOURCE_ID, contentHash)).isTrue();

        byte[] idempotencyKey = HexFormat.of().parseHex(
                "ffeeddccbbaa99887766554433221100ffeeddccbbaa99887766554433221100");
        jobs.insert(JOB_ID, "KB-RECEPTION-IT-003", idempotencyKey, VERSION_ID, USER_ID);

        assertThat(jdbc.queryForObject(
                "SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, VERSION_ID))
                .isEqualTo("UPLOADED");
        assertThat(jdbc.queryForObject(
                "SELECT status FROM ops_index_job WHERE id = ?", String.class, JOB_ID))
                .isEqualTo("PENDING");
        assertThat(jdbc.queryForObject(
                "SELECT job_type FROM ops_index_job WHERE id = ?", String.class, JOB_ID))
                .isEqualTo("KNOWLEDGE_INDEX");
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
