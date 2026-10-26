package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagFeedbackReason;
import com.example.smartmall.rag.infrastructure.JdbcRagConversationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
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
    private static final long CLAIM_USER_ID = 88050002L;
    private static final String CLAIM_TRACE_ID = "01K80000000000000000000013";
    private static final long FEEDBACK_USER_ID = 88050101L;
    private static final long FEEDBACK_SESSION_ID = 88050102L;
    private static final String FEEDBACK_SESSION_NO = "01K80000000000000000000041";
    private static final long FEEDBACK_ASSISTANT_MESSAGE_ID = 88050103L;
    private static final String FEEDBACK_ASSISTANT_MESSAGE_NO = "01K80000000000000000000042";
    private static final long FEEDBACK_USER_MESSAGE_ID = 88050104L;
    private static final String FEEDBACK_USER_MESSAGE_NO = "01K80000000000000000000043";
    private static final long HISTORY_USER_ID = 88050201L;
    private static final long HISTORY_SESSION_ID = 88050202L;
    private static final String HISTORY_SESSION_NO = "01K80000000000000000000051";
    private static final long HISTORY_USER_MESSAGE_ID = 88050203L;
    private static final String HISTORY_USER_MESSAGE_NO = "01K80000000000000000000052";
    private static final long HISTORY_ASSISTANT_MESSAGE_ID = 88050204L;
    private static final String HISTORY_ASSISTANT_MESSAGE_NO = "01K80000000000000000000053";
    private static final String HISTORY_TRACE_ID = "01K80000000000000000000054";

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
        repository = new JdbcRagConversationRepository(jdbc,new com.example.smartmall.rag.infrastructure.GuidePlanSnapshotReader());
    }

    @BeforeEach
    void reset() {
        jdbc.update("DELETE FROM sys_audit_log WHERE target_type = 'AI_CHAT_SESSION' AND target_id = ?", SESSION_NO);
        jdbc.update("DELETE FROM ai_chat_message WHERE session_id = ?", SESSION_ID);
        jdbc.update("DELETE FROM ai_chat_session WHERE id = ?", SESSION_ID);
        jdbc.update("DELETE FROM sys_user WHERE id = ?", CLAIM_USER_ID);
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
    void claimsActiveGuestSessionForUserAndWritesAuditAtomically() {
        jdbc.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, 'fixture-hash', 'Claim User', 'ACTIVE')
                """, CLAIM_USER_ID, "rag-claim-" + CLAIM_USER_ID);
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        tx.executeWithoutResult(status -> assertThat(repository.claimGuestSession(
                SESSION_NO, owner, CLAIM_USER_ID, CLAIM_TRACE_ID, NOW)).isTrue());

        assertThat(jdbc.queryForObject("SELECT user_id FROM ai_chat_session WHERE id = ?", Long.class, SESSION_ID))
                .isEqualTo(CLAIM_USER_ID);
        assertThat(jdbc.queryForObject("SELECT guest_key_hash FROM ai_chat_session WHERE id = ?", byte[].class,
                SESSION_ID)).isNull();
        assertThat(jdbc.queryForObject("SELECT version FROM ai_chat_session WHERE id = ?", Integer.class, SESSION_ID))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE trace_id = ?", Integer.class,
                CLAIM_TRACE_ID)).isEqualTo(1);
        assertThat(repository.claimGuestSession(SESSION_NO, owner, CLAIM_USER_ID, CLAIM_TRACE_ID, NOW)).isFalse();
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
    void transitionsAssistantMessageOnlyFromExpectedState() {
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        tx.executeWithoutResult(status -> {
            var session = repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW).orElseThrow();
            repository.appendMessage(SESSION_ID + 4, "01K80000000000000000000024", session,
                    ChatSenderType.ASSISTANT, null, "", digest(""), ChatMessageStatus.PENDING,
                    "01K80000000000000000000025", 0, null, NOW);
        });

        assertThat(repository.transitionMessage("01K80000000000000000000024", ChatMessageStatus.PENDING,
                ChatMessageStatus.STREAMING, "", digest(""), 0, null, NOW)).isTrue();
        assertThat(repository.transitionMessage("01K80000000000000000000024", ChatMessageStatus.PENDING,
                ChatMessageStatus.FAILED, "late", digest("late"), 0,
                "{\"code\":\"late\"}", NOW)).isFalse();
        assertThat(jdbc.queryForObject("SELECT status FROM ai_chat_message WHERE id = ?", String.class,
                SESSION_ID + 4)).isEqualTo("STREAMING");
    }

    @Test
    void recoversOnlyStaleNonterminalAssistantMessagesInBoundedBatches() {
        Object[][] messages = {
                { 88050031L, "01K80000000000000000000031", 0, "ASSISTANT", "PENDING", NOW.minusMinutes(2) },
                { 88050032L, "01K80000000000000000000032", 1, "ASSISTANT", "STREAMING", NOW.minusMinutes(2) },
                { 88050033L, "01K80000000000000000000033", 2, "ASSISTANT", "PENDING", NOW },
                { 88050034L, "01K80000000000000000000034", 3, "USER", "PENDING", NOW.minusMinutes(2) },
                { 88050035L, "01K80000000000000000000035", 4, "ASSISTANT", "COMPLETED", NOW.minusMinutes(2) }
        };
        for (Object[] message : messages) {
            jdbc.update("""
                    INSERT INTO ai_chat_message
                        (id, message_no, session_id, sequence_no, sender_type, content, content_hash,
                         status, trace_id, token_count, created_at)
                    VALUES (?, ?, ?, ?, ?, '', ?, ?, NULL, 0, ?)
                    """, message[0], message[1], SESSION_ID, message[2], message[3], digest(""), message[4], message[5]);
        }

        assertThat(repository.failStaleAssistantMessages(NOW.minusMinutes(1), 1, "recovered",
                digest("recovered"), "{\"code\":\"RAG_STREAM_RECOVERY_TIMEOUT\"}")).isEqualTo(1);
        assertThat(repository.failStaleAssistantMessages(NOW.minusMinutes(1), 10, "recovered",
                digest("recovered"), "{\"code\":\"RAG_STREAM_RECOVERY_TIMEOUT\"}")).isEqualTo(1);
        assertThat(repository.failStaleAssistantMessages(NOW.minusMinutes(1), 10, "recovered",
                digest("recovered"), "{\"code\":\"RAG_STREAM_RECOVERY_TIMEOUT\"}")).isZero();

        assertThat(jdbc.queryForList("""
                SELECT message_no, status, content,
                       JSON_UNQUOTE(JSON_EXTRACT(metadata_json, '$.code')) AS failure_code
                  FROM ai_chat_message WHERE session_id = ? ORDER BY sequence_no
                """, SESSION_ID)).satisfiesExactly(
                        row -> assertThat(row).containsEntry("status", "FAILED")
                                .containsEntry("content", "recovered")
                                .containsEntry("failure_code", "RAG_STREAM_RECOVERY_TIMEOUT"),
                        row -> assertThat(row).containsEntry("status", "FAILED")
                                .containsEntry("content", "recovered")
                                .containsEntry("failure_code", "RAG_STREAM_RECOVERY_TIMEOUT"),
                        row -> assertThat(row).containsEntry("status", "PENDING").containsEntry("content", ""),
                        row -> assertThat(row).containsEntry("status", "PENDING").containsEntry("content", ""),
                        row -> assertThat(row).containsEntry("status", "COMPLETED").containsEntry("content", ""));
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

    @Test
    void persistsFeedbackOnlyForOwnedCompletedAssistantAndUpdatesDuplicate() {
        resetFeedbackFixture();
        try {
            ConversationOwner owner = new ConversationOwner(FEEDBACK_USER_ID, null);

            var first = repository.saveOwnedFeedback(FEEDBACK_ASSISTANT_MESSAGE_NO, owner, 1,
                    RagFeedbackReason.NOT_RELEVANT, "too broad", NOW);
            long feedbackId = first.id();
            assertThat(first.messageNo()).isEqualTo(FEEDBACK_ASSISTANT_MESSAGE_NO);
            assertThat(first.rating()).isEqualTo(1);
            assertThat(first.reason()).isEqualTo(RagFeedbackReason.NOT_RELEVANT);

            var updated = repository.saveOwnedFeedback(FEEDBACK_ASSISTANT_MESSAGE_NO, owner, -1,
                    RagFeedbackReason.TOOL_ERROR, null, NOW.plusMinutes(1));
            assertThat(updated.id()).isEqualTo(feedbackId);
            assertThat(updated.rating()).isEqualTo(-1);
            assertThat(updated.reason()).isEqualTo(RagFeedbackReason.TOOL_ERROR);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_feedback WHERE message_id = ?",
                    Integer.class, FEEDBACK_ASSISTANT_MESSAGE_ID)).isEqualTo(1);

            assertThatThrownBy(() -> repository.saveOwnedFeedback(FEEDBACK_USER_MESSAGE_NO, owner, 1,
                    null, null, NOW))
                    .isInstanceOf(ApiException.class)
                    .extracting(error -> ((ApiException) error).errorCode())
                    .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
            assertThatThrownBy(() -> repository.saveOwnedFeedback(FEEDBACK_ASSISTANT_MESSAGE_NO,
                    new ConversationOwner(88050105L, null), 1, null, null, NOW))
                    .isInstanceOf(ApiException.class)
                    .extracting(error -> ((ApiException) error).errorCode())
                    .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        } finally {
            cleanupFeedbackFixture();
        }
    }

    @Test
    void readsOwnedMessagesWithCitationsAndLookahead() {
        resetHistoryFixture();
        try {
            ConversationOwner owner = new ConversationOwner(HISTORY_USER_ID, null);
            var messages = repository.findOwnedMessages(HISTORY_SESSION_NO, owner, 2, NOW);
            assertThat(messages).hasSize(2);
            assertThat(messages.get(0).messageNo()).isEqualTo(HISTORY_USER_MESSAGE_NO);
            assertThat(messages.get(1).messageNo()).isEqualTo(HISTORY_ASSISTANT_MESSAGE_NO);
            assertThat(messages.get(1).citations()).singleElement().satisfies(citation -> {
                assertThat(citation.sourceTitle()).isEqualTo("Returns policy");
                assertThat(citation.quote()).isEqualTo("Seven days");
            });
            assertThat(repository.findOwnedAssistantStream(HISTORY_TRACE_ID, owner, NOW)).get()
                    .satisfies(stream -> {
                        assertThat(stream.traceId()).isEqualTo(HISTORY_TRACE_ID);
                        assertThat(stream.sessionNo()).isEqualTo(HISTORY_SESSION_NO);
                        assertThat(stream.messageNo()).isEqualTo(HISTORY_ASSISTANT_MESSAGE_NO);
                        assertThat(stream.status()).isEqualTo(ChatMessageStatus.COMPLETED);
                    });
            assertThat(repository.findOwnedAssistantStream(HISTORY_TRACE_ID,
                    new ConversationOwner(88050205L, null), NOW)).isEmpty();
            assertThat(repository.findOwnedMessages(HISTORY_SESSION_NO,
                    new ConversationOwner(88050205L, null), 10, NOW)).isEmpty();
        } finally {
            cleanupHistoryFixture();
        }
    }

    private void resetFeedbackFixture() {
        cleanupFeedbackFixture();
        jdbc.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, 'test-password-hash', 'Feedback User', 'ACTIVE')
                """, FEEDBACK_USER_ID, "rag-feedback-" + FEEDBACK_USER_ID);
        jdbc.update("""
                INSERT INTO ai_chat_session
                    (id, session_no, user_id, guest_key_hash, title, status, last_message_at, expires_at, version,
                     created_at, updated_at)
                VALUES (?, ?, ?, NULL, 'Feedback session', 'ACTIVE', ?, ?, 0, ?, ?)
                """, FEEDBACK_SESSION_ID, FEEDBACK_SESSION_NO, FEEDBACK_USER_ID, NOW, NOW.plusDays(30), NOW, NOW);
        jdbc.update("""
                INSERT INTO ai_chat_message
                    (id, message_no, session_id, sequence_no, sender_type, sender_user_id, content, content_hash,
                     status, token_count, created_at)
                VALUES (?, ?, ?, 0, 'ASSISTANT', NULL, 'answer', ?, 'COMPLETED', 1, ?)
                """, FEEDBACK_ASSISTANT_MESSAGE_ID, FEEDBACK_ASSISTANT_MESSAGE_NO, FEEDBACK_SESSION_ID,
                digest("answer"), NOW);
        jdbc.update("""
                INSERT INTO ai_chat_message
                    (id, message_no, session_id, sequence_no, sender_type, sender_user_id, content, content_hash,
                     status, token_count, created_at)
                VALUES (?, ?, ?, 1, 'USER', ?, 'question', ?, 'COMPLETED', 1, ?)
                """, FEEDBACK_USER_MESSAGE_ID, FEEDBACK_USER_MESSAGE_NO, FEEDBACK_SESSION_ID, FEEDBACK_USER_ID,
                digest("question"), NOW);
    }

    private void cleanupFeedbackFixture() {
        jdbc.update("DELETE FROM ai_message_feedback WHERE message_id IN (?, ?)",
                FEEDBACK_ASSISTANT_MESSAGE_ID, FEEDBACK_USER_MESSAGE_ID);
        jdbc.update("DELETE FROM ai_chat_message WHERE id IN (?, ?)",
                FEEDBACK_ASSISTANT_MESSAGE_ID, FEEDBACK_USER_MESSAGE_ID);
        jdbc.update("DELETE FROM ai_chat_session WHERE id = ?", FEEDBACK_SESSION_ID);
        jdbc.update("DELETE FROM sys_user WHERE id = ?", FEEDBACK_USER_ID);
    }

    private void resetHistoryFixture() {
        cleanupHistoryFixture();
        jdbc.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, 'test-password-hash', 'History User', 'ACTIVE')
                """, HISTORY_USER_ID, "rag-history-" + HISTORY_USER_ID);
        jdbc.update("""
                INSERT INTO ai_chat_session
                    (id, session_no, user_id, guest_key_hash, title, status, last_message_at, expires_at, version,
                     created_at, updated_at)
                VALUES (?, ?, ?, NULL, 'History session', 'ACTIVE', ?, ?, 0, ?, ?)
                """, HISTORY_SESSION_ID, HISTORY_SESSION_NO, HISTORY_USER_ID, NOW, NOW.plusDays(30), NOW, NOW);
        jdbc.update("""
                INSERT INTO ai_chat_message
                    (id, message_no, session_id, sequence_no, sender_type, sender_user_id, content, content_hash,
                     status, trace_id, token_count, created_at)
                VALUES (?, ?, ?, 0, 'USER', ?, 'question', ?, 'COMPLETED', NULL, 1, ?),
                       (?, ?, ?, 1, 'ASSISTANT', NULL, 'answer', ?, 'COMPLETED', ?, 1, ?)
                """, HISTORY_USER_MESSAGE_ID, HISTORY_USER_MESSAGE_NO, HISTORY_SESSION_ID, HISTORY_USER_ID,
                digest("question"), NOW, HISTORY_ASSISTANT_MESSAGE_ID, HISTORY_ASSISTANT_MESSAGE_NO,
                HISTORY_SESSION_ID, digest("answer"), HISTORY_TRACE_ID, NOW);
        jdbc.update("""
                INSERT INTO ai_message_citation
                    (id, message_id, ordinal, source_title_snapshot, source_version_snapshot, page_no, quote_snapshot)
                VALUES (?, ?, 1, 'Returns policy', 2, 3, 'Seven days')
                """, 88050205L, HISTORY_ASSISTANT_MESSAGE_ID);
    }

    private void cleanupHistoryFixture() {
        jdbc.update("DELETE FROM ai_message_citation WHERE message_id = ?", HISTORY_ASSISTANT_MESSAGE_ID);
        jdbc.update("DELETE FROM ai_chat_message WHERE id IN (?, ?)",
                HISTORY_USER_MESSAGE_ID, HISTORY_ASSISTANT_MESSAGE_ID);
        jdbc.update("DELETE FROM ai_chat_session WHERE id = ?", HISTORY_SESSION_ID);
        jdbc.update("DELETE FROM sys_user WHERE id = ?", HISTORY_USER_ID);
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
