package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.knowledge.domain.KnowledgeChunkWriteRepository;
import com.example.smartmall.knowledge.domain.KnowledgeIndexedChunk;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeChunkWriteRepository;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionWriteRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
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
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class KnowledgeChunkWriteRepositoryIT {

    private static final long VERSION_ID = 88142004L;
    private static final long SOURCE_ID = 88041001L;
    private static JdbcTemplate jdbc;
    private static KnowledgeChunkWriteRepository repository;

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_knowledge_chunk_write_it")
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
        repository = new JdbcKnowledgeChunkWriteRepository(jdbc);
    }

    @BeforeEach
    void insertVersion() {
        new JdbcKnowledgeVersionWriteRepository(jdbc).insert(VERSION_ID, SOURCE_ID, 99,
                88031001L, HexFormat.of().parseHex(
                        "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"));
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM ai_knowledge_chunk WHERE knowledge_version_id = ?", VERSION_ID);
        jdbc.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
    }

    @Test
    void registersVerifiedRowsAndAllowsIdenticalRetry() {
        List<KnowledgeIndexedChunk> chunks = chunks();
        LocalDateTime indexedAt = LocalDateTime.of(2026, 10, 12, 10, 0);

        repository.registerIndexed(SOURCE_ID, VERSION_ID, chunks, indexedAt);
        repository.registerIndexed(SOURCE_ID, VERSION_ID, chunks, indexedAt.plusSeconds(1));

        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id = ?",
                Integer.class, VERSION_ID)).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT chunk_count FROM ai_knowledge_version WHERE id = ?", Integer.class, VERSION_ID))
                .isEqualTo(2);
    }

    @Test
    void rejectsExistingRowWhenVerifiedPayloadDiffers() {
        List<KnowledgeIndexedChunk> chunks = chunks();
        repository.registerIndexed(SOURCE_ID, VERSION_ID, chunks, LocalDateTime.now());
        KnowledgeIndexedChunk changed = new KnowledgeIndexedChunk(1, 1, 1, 4,
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "22:1");

        assertThatThrownBy(() -> repository.registerIndexed(SOURCE_ID, VERSION_ID,
                List.of(changed, chunks.get(1)), LocalDateTime.now()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("provenance");
    }

    private static List<KnowledgeIndexedChunk> chunks() {
        return List.of(
                new KnowledgeIndexedChunk(1, 1, 1, 5,
                        "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff", "22:1"),
                new KnowledgeIndexedChunk(2, 2, 2, 6,
                        "ffeeddccbbaa99887766554433221100ffeeddccbbaa99887766554433221100", "22:2"));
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
