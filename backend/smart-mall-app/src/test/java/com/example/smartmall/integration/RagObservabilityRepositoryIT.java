package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.rag.application.RagTracePersistenceService;
import com.example.smartmall.rag.domain.CitationSnapshot;
import com.example.smartmall.rag.domain.RagTracePersistenceResult;
import com.example.smartmall.rag.domain.RagRetrievalCandidate;
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
import com.example.smartmall.rag.domain.TraceSnapshot;
import com.example.smartmall.rag.infrastructure.JdbcRagObservabilityRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** MySQL contract tests for redacted trace, retrieval-hit and citation persistence. */
@Testcontainers
class RagObservabilityRepositoryIT {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_rag_observability_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    private static JdbcTemplate jdbc;
    private static TransactionTemplate tx;
    private static RagTracePersistenceService service;

    @BeforeAll
    static void migrateAndSeed() throws Exception {
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        var dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        Path backend = locateBackend();
        load(backend.resolve("deploy/seed/catalog-demo.sql"));
        load(backend.resolve("deploy/seed/knowledge-demo.sql"));
        service = new RagTracePersistenceService(new JdbcRagObservabilityRepository(jdbc), new ObjectMapper(),
                Clock.fixed(Instant.parse("2026-10-17T03:00:00Z"), ZoneOffset.UTC));
        jdbc.update("""
                INSERT INTO ai_chat_session
                    (id, session_no, user_id, title, status, last_message_at, expires_at, version)
                VALUES (88051001, '01KDM0CHAT0000000000000001', 88000001, 'Observability IT', 'ACTIVE',
                        '2026-10-17 03:00:00.000', '2026-11-16 03:00:00.000', 0)
                """);
        jdbc.update("""
                INSERT INTO ai_chat_message
                    (id, message_no, session_id, sequence_no, sender_type, content, content_hash, status, token_count)
                VALUES (88052001, '01KDM0CHAT0000000000000011', 88051001, 0, 'USER',
                        '这款耳机支持多设备切换吗？', UNHEX(SHA2('integration-user-001', 256)), 'COMPLETED', 14),
                       (88052002, '01KDM0CHAT0000000000000012', 88051001, 1, 'ASSISTANT',
                        '演示回复。', UNHEX(SHA2('integration-assistant-002', 256)), 'COMPLETED', 4),
                       (88052003, '01KDM0CHAT0000000000000013', 88051001, 2, 'ASSISTANT',
                        '支持多设备快速切换。', UNHEX(SHA2('integration-assistant-003', 256)), 'COMPLETED', 8),
                       (88052004, '01KDM0CHAT0000000000000014', 88051001, 3, 'ASSISTANT',
                        '回滚验证。', UNHEX(SHA2('integration-assistant-004', 256)), 'COMPLETED', 4)
                """);
    }

    @Test
    void persistsHashHitsAndCitationWithoutRawQueryOrVector() {
        RagTracePersistenceResult result = tx.execute(status -> service.persist(trace("原始问题不应落库"),
                List.of(candidate()),
                List.of(citation())));

        assertThat(result.hitCount()).isOne();
        assertThat(result.citationCount()).isOne();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE trace_id = ?", Integer.class,
                result.traceId())).isOne();
        assertThat(jdbc.queryForObject("SELECT OCTET_LENGTH(query_hash) FROM ai_trace WHERE trace_id = ?", Integer.class,
                result.traceId())).isEqualTo(32);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_retrieval_hit WHERE trace_pk = ?", Integer.class,
                result.tracePk())).isOne();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE message_id = ?", Integer.class,
                88052003L)).isOne();
    }

    @Test
    void rollsBackTraceAndHitsWhenCitationFails() {
        String traceId = "01KDM0TRACE000000000000003";
        jdbc.update("""
                INSERT INTO ai_message_citation
                    (id, message_id, ordinal, source_title_snapshot, quote_snapshot)
                VALUES (88055009, 88052004, 1, 'existing citation', 'pre-existing')
                """);
        CitationSnapshot duplicateOrdinal = new CitationSnapshot(88041001L, 88042002L, 88043001L, 88010001L, 1,
                1, "智听 Pro 商品知识", 2, "支持多设备快速切换。");
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> service.persist(new TraceSnapshot(traceId,
                "rollback", 88051001L, 88000001L, 88052001L, 88052004L, "KNOWLEDGE", "COMPLETED",
                null, null, null, null,
                1, 1, 0, 1, 0, 1, 1, 2, 1, 1, null,
                Instant.parse("2026-10-17T03:00:00Z").atOffset(ZoneOffset.UTC).toLocalDateTime(),
                Instant.parse("2026-10-17T03:00:00.100Z").atOffset(ZoneOffset.UTC).toLocalDateTime()),
                List.of(candidate()),
                List.of(duplicateOrdinal)))).isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE trace_id = ?", Integer.class, traceId))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_retrieval_hit WHERE trace_pk IN "
                + "(SELECT id FROM ai_trace WHERE trace_id = ?)", Integer.class, traceId)).isZero();
    }

    @Test
    void databaseForeignKeyStillRejectsUnknownAssistantMessage() {
        TraceSnapshot trace = new TraceSnapshot("01KDM0TRACE000000000000004", "orphan", 88051001L, 88000001L,
                88052001L, 999999999L, "KNOWLEDGE", "COMPLETED", null, null, null, null, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, null,
                Instant.parse("2026-10-17T03:00:00Z").atOffset(ZoneOffset.UTC).toLocalDateTime(), null);
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> service.persist(trace, List.of(), List.of())))
                .isInstanceOf(RuntimeException.class);
    }

    private static TraceSnapshot trace(String query) {
        return new TraceSnapshot("01KDM0TRACE000000000000005", query, 88051001L, 88000001L, 88052001L,
                88052003L, "KNOWLEDGE", "COMPLETED", null, null, null, "knowledge-v2", 1, 1, 0,
                42, 0, 180, 260, 482, 44, 28, null,
                Instant.parse("2026-10-17T03:00:00Z").atOffset(ZoneOffset.UTC).toLocalDateTime(),
                Instant.parse("2026-10-17T03:00:00.500Z").atOffset(ZoneOffset.UTC).toLocalDateTime());
    }

    private static RagRetrievalCandidate candidate() {
        String content = "支持多设备快速切换。具体以当前商品知识版本为准。";
        RetrievalHitSnapshot hit = new RetrievalHitSnapshot("RRF", 1, 88043001L, 88041001L, 88042002L,
                88010001L, 0.91, true, 1, sha256(content), "{\"channel\":\"hybrid\"}");
        return new RagRetrievalCandidate(hit, content, "智听 Pro 商品知识", 2);
    }

    private static String sha256(String content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new AssertionError(exception);
        }
    }

    private static CitationSnapshot citation() {
        return new CitationSnapshot(88041001L, 88042002L, 88043001L, 88010001L, 1, 1,
                "智听 Pro 商品知识", 2, "支持多设备快速切换。");
    }

    private static Path locateBackend() {
        Path working = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path fromModule = working.resolve("../").normalize();
        return Files.exists(fromModule.resolve("deploy/seed/catalog-demo.sql")) ? fromModule : working;
    }

    private static void load(Path script) throws Exception {
        try (Connection connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            ScriptUtils.executeSqlScript(connection, new org.springframework.core.io.FileSystemResource(script));
        }
    }
}
