package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.infrastructure.JdbcRagConversationRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** MySQL contract tests for owner isolation, expiry, JSON metadata and locked message sequencing. */
@Testcontainers
class RagConversationRepositoryIT {

    private static final long SESSION_ID = 88050001L;
    private static final String SESSION_NO = "01K80000000000000000000011";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 14, 12, 0);
    private static final byte[] OWNER_HASH = digest("rag-owner-it");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_rag_conversation_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    private static JdbcTemplate jdbc;
    private static TransactionTemplate tx;
    private static JdbcRagConversationRepository repository;

    @BeforeAll
    static void migrate() {
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        var dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        repository = new JdbcRagConversationRepository(jdbc);
    }

    @BeforeEach
    void reset() {
        jdbc.update("DELETE FROM ai_chat_message WHERE session_id = ?", SESSION_ID);
        jdbc.update("DELETE FROM ai_chat_session WHERE id = ?", SESSION_ID);
        jdbc.update("""
                INSERT INTO ai_chat_session
                    (id, session_no, user_id, guest_key_hash, title, status, last_message_at, expires_at, version,
                     created_at, updated_at)
                VALUES (?, ?, NULL, ?, 'Integration session', 'ACTIVE', ?, ?, 0, ?, ?)
                """, SESSION_ID, SESSION_NO, OWNER_HASH, NOW, NOW.plusDays(30), NOW, NOW);
    }

    @AfterAll
    static void cleanup() {
        if (jdbc != null) {
            jdbc.update("DELETE FROM ai_chat_message WHERE session_id = ?", SESSION_ID);
            jdbc.update("DELETE FROM ai_chat_session WHERE id = ?", SESSION_ID);
        }
    }

    @Test
    void readsOnlyMatchingOwnerAndRejectsExpiredSession() {
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        assertThat(repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW)).isPresent();
        assertThat(repository.findOwnedActiveSessionForUpdate(SESSION_NO, owner, NOW)).isPresent();
        assertThat(repository.findOwnedActiveSessionForUpdate("01K80000000000000000000099", owner, NOW)).isEmpty();
        assertThat(repository.findOwnedActiveSessionForUpdate(SESSION_ID,
                new ConversationOwner(null, digest("wrong-owner")), NOW)).isEmpty();
        assertThat(repository.findOwnedActiveSessionForUpdate(SESSION_NO,
                new ConversationOwner(null, digest("wrong-owner")), NOW)).isEmpty();
        assertThat(repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW.plusDays(31))).isEmpty();
    }

    @Test
    void listsAndSoftDeletesOnlyTheOwnedSession() {
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        assertThat(repository.findOwnedActiveSessions(owner, 10))
                .extracting(session -> session.sessionNo())
                .containsExactly(SESSION_NO);

        assertThat(repository.softDeleteOwnedSession(SESSION_NO, owner, NOW)).isTrue();
        assertThat(repository.findOwnedActiveSessions(owner, 10)).isEmpty();
        assertThat(repository.softDeleteOwnedSession(SESSION_NO,
                new ConversationOwner(null, digest("wrong-owner")), NOW)).isFalse();
        assertThat(jdbc.queryForObject("SELECT status FROM ai_chat_session WHERE id = ?", String.class,
                SESSION_ID)).isEqualTo("DELETED");
    }

    @Test
    void persistsMetadataHashAndUpdatesSessionVersion() {
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        tx.executeWithoutResult(status -> {
            var session = repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW).orElseThrow();
            repository.appendMessage(SESSION_ID + 1, "01K80000000000000000000012", session, ChatSenderType.USER,
                    null, "hello", digest("hello"), ChatMessageStatus.COMPLETED, null, 4,
                    "{\"mode\":\"test\"}", NOW);
        });
        assertThat(jdbc.queryForObject("SELECT sequence_no FROM ai_chat_message WHERE id = ?", Integer.class,
                SESSION_ID + 1)).isZero();
        assertThat(jdbc.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(metadata_json, '$.mode')) "
                + "FROM ai_chat_message WHERE id = ?", String.class, SESSION_ID + 1)).isEqualTo("test");
        assertThat(jdbc.queryForObject("SELECT version FROM ai_chat_session WHERE id = ?", Integer.class, SESSION_ID))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT last_message_at FROM ai_chat_session WHERE id = ?", LocalDateTime.class,
                SESSION_ID)).isEqualTo(NOW);
    }

    @Test
    void concurrentAppendsReceiveUniqueOrderedSequences() throws Exception {
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> tasks = List.of(
                    () -> appendInTransaction(owner, 88050011L, "01K80000000000000000000021", "one"),
                    () -> appendInTransaction(owner, 88050012L, "01K80000000000000000000022", "two"));
            List<Future<Integer>> results = executor.invokeAll(tasks);
            assertThat(results).extracting(this::getUnchecked).containsExactlyInAnyOrder(0, 1);
            assertThat(jdbc.queryForList("SELECT sequence_no FROM ai_chat_message WHERE session_id = ? "
                    + "ORDER BY sequence_no", Integer.class, SESSION_ID)).containsExactly(0, 1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsInvalidJsonAtMySqlBoundary() {
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            var session = repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW).orElseThrow();
            repository.appendMessage(SESSION_ID + 3, "01K80000000000000000000023", session, ChatSenderType.USER,
                    null, "bad", digest("bad"), ChatMessageStatus.COMPLETED, null, 0, "not-json", NOW);
        })).isInstanceOf(RuntimeException.class);
    }

    private Integer appendInTransaction(ConversationOwner owner, long messageId, String messageNo, String content) {
        return tx.execute(status -> {
            var session = repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW).orElseThrow();
            return repository.appendMessage(messageId, messageNo, session, ChatSenderType.USER, null, content,
                    digest(content), ChatMessageStatus.COMPLETED, null, 0, null, NOW).sequenceNo();
        });
    }

    private Integer getUnchecked(Future<Integer> future) {
        try {
            return future.get();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private static byte[] digest(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new AssertionError(exception);
        }
    }
}
