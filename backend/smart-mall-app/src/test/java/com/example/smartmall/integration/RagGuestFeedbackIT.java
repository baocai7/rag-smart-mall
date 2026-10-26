package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.rag.infrastructure.JdbcRagConversationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.concurrent.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.*;

/** Synthetic fixtures in a disposable database; no shared development data or cleanup SQL. */
@Testcontainers
class RagGuestFeedbackIT {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("rag_guest_feedback_it").withUsername("test").withPassword("test");
    static JdbcTemplate jdbc;
    static JdbcRagConversationRepository repository;
    static TransactionTemplate tx;
    static final TraceIdGenerator IDS = new TraceIdGenerator();
    static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 19, 6, 0);

    @BeforeAll
    static void prepare() {
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        var ds = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(ds);
        repository = new JdbcRagConversationRepository(jdbc,new com.example.smartmall.rag.infrastructure.GuidePlanSnapshotReader());
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
    }

    @Test
    void guestCanUpdateOnlyOneFeedbackAndNeverBecomesUserZero() {
        var fixture = fixture();
        var first = feedback(fixture, fixture.owner(), 1);
        var updated = feedback(fixture, fixture.owner(), -1);
        assertThat(first.userId()).isNull();
        assertThat(updated.id()).isEqualTo(first.id());
        assertThat(updated.createdAt()).isEqualTo(first.createdAt());
        assertThat(updated.rating()).isEqualTo(-1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_feedback WHERE message_id = ?",
                Integer.class, fixture.messageId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT guest_key_hash FROM ai_message_feedback WHERE id = ?",
                byte[].class, first.id())).containsExactly(fixture.owner().guestKeyHashCopy());
    }

    @Test
    void wrongGuestAndUnrelatedUserCannotOverwriteFeedback() {
        var fixture = fixture();
        var original = feedback(fixture, fixture.owner(), 1);
        assertNotFound(() -> feedback(fixture, new ConversationOwner(null, digest("other-browser")), -1));
        assertNotFound(() -> feedback(fixture, new ConversationOwner(user(), null), -1));
        assertThat(jdbc.queryForObject("SELECT rating FROM ai_message_feedback WHERE id = ?",
                Integer.class, original.id())).isEqualTo(1);
    }

    @Test
    void expiredAndDeletedSessionsCannotReceiveFeedback() {
        for (String mutation : new String[] {
                "expires_at = '2026-10-18 00:00:00'", "status = 'DELETED', deleted_at = CURRENT_TIMESTAMP(3)"}) {
            var fixture = fixture();
            jdbc.update("UPDATE ai_chat_session SET " + mutation + " WHERE id = ?", fixture.sessionId());
            assertNotFound(() -> feedback(fixture, fixture.owner(), 1));
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_feedback WHERE message_id = ?",
                    Integer.class, fixture.messageId())).isZero();
        }
    }

    @Test
    void unfinishedUserAndDeletedMessagesCannotReceiveFeedback() {
        for (String mutation : new String[] {"status = 'STREAMING'", "sender_type = 'USER'",
                "deleted_at = CURRENT_TIMESTAMP(3)"}) {
            var fixture = fixture();
            jdbc.update("UPDATE ai_chat_message SET " + mutation + " WHERE id = ?", fixture.messageId());
            assertNotFound(() -> feedback(fixture, fixture.owner(), 1));
        }
    }

    @Test
    void claimingSessionTransfersExistingFeedbackAndRevokesGuestProof() {
        var fixture = fixture();
        var first = feedback(fixture, fixture.owner(), 1);
        long userId = user();
        tx.executeWithoutResult(status -> assertThat(repository.claimGuestSession(fixture.sessionNo(),
                fixture.owner(), userId, IDS.next(), NOW)).isTrue());
        assertThat(jdbc.queryForObject("SELECT user_id FROM ai_message_feedback WHERE id = ?",
                Long.class, first.id())).isEqualTo(userId);
        assertThat(jdbc.queryForObject("SELECT guest_key_hash FROM ai_message_feedback WHERE id = ?",
                byte[].class, first.id())).isNull();
        assertNotFound(() -> feedback(fixture, fixture.owner(), -1));
        var updated = feedback(fixture, new ConversationOwner(userId, null), -1);
        assertThat(updated.id()).isEqualTo(first.id());
        assertThat(updated.userId()).isEqualTo(userId);
    }

    @Test
    void auditFailureRollsBackSessionAndFeedbackTransfer() {
        var fixture = fixture();
        var first = feedback(fixture, fixture.owner(), 1);
        long userId = user();
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> repository.claimGuestSession(
                fixture.sessionNo(), fixture.owner(), userId, "x".repeat(40), NOW)))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThat(feedback(fixture, fixture.owner(), -1).id()).isEqualTo(first.id());
        assertThat(jdbc.queryForObject("SELECT user_id FROM ai_chat_session WHERE id = ?",
                Long.class, fixture.sessionId())).isNull();
    }

    @Test
    void concurrentGuestFeedbackWaitsForClaimThenRejectsOldProof() throws Exception {
        var fixture = fixture();
        var first = feedback(fixture, fixture.owner(), 1);
        long userId = user();
        var claimed = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var feedbackStarted = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var claim = executor.submit(() -> tx.executeWithoutResult(status -> {
                assertThat(repository.claimGuestSession(fixture.sessionNo(), fixture.owner(), userId, IDS.next(), NOW))
                        .isTrue();
                claimed.countDown();
                await(release);
            }));
            assertThat(claimed.await(5, TimeUnit.SECONDS)).isTrue();
            var late = executor.submit(() -> {
                feedbackStarted.countDown();
                assertNotFound(() -> feedback(fixture, fixture.owner(), -1));
            });
            assertThat(feedbackStarted.await(5, TimeUnit.SECONDS)).isTrue();
            release.countDown();
            claim.get(5, TimeUnit.SECONDS);
            late.get(5, TimeUnit.SECONDS);
            assertThat(jdbc.queryForObject("SELECT rating FROM ai_message_feedback WHERE id = ?",
                    Integer.class, first.id())).isEqualTo(1);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    private RagMessageFeedback feedback(Fixture fixture, ConversationOwner owner, int rating) {
        return tx.execute(status -> repository.saveOwnedFeedback(fixture.messageNo(), owner,
                rating, RagFeedbackReason.NOT_RELEVANT, "synthetic feedback", NOW));
    }

    private Fixture fixture() {
        var owner = new ConversationOwner(null, digest(IDS.next()));
        long sessionId = IdWorker.getId();
        String sessionNo = IDS.next();
        long messageId = IdWorker.getId();
        String messageNo = IDS.next();
        tx.executeWithoutResult(status -> {
            var session = repository.createSession(sessionId, sessionNo, owner, null,
                    "Synthetic feedback session", NOW, NOW.plusDays(30));
            repository.appendMessage(messageId, messageNo, session, ChatSenderType.ASSISTANT, null,
                    "synthetic answer", digest("synthetic answer"), ChatMessageStatus.COMPLETED, null, 1, null, NOW);
        });
        return new Fixture(sessionId, sessionNo, messageId, messageNo, owner);
    }

    private long user() {
        long id = IdWorker.getId();
        jdbc.update("INSERT INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, ?, 'fixture', 'Test', 'ACTIVE')",
                id, "guest-feedback-" + id);
        return id;
    }

    private static byte[] digest(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
    }

    private void assertNotFound(org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    private void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Test transaction timed out.");
        } catch (InterruptedException exception) { Thread.currentThread().interrupt(); throw new IllegalStateException(exception); }
    }

    private record Fixture(long sessionId, String sessionNo, long messageId, String messageNo,
            ConversationOwner owner) { }
}
