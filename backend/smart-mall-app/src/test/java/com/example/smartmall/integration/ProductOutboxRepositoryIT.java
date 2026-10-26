package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.search.domain.ProductIndexFailure;
import com.example.smartmall.search.domain.ProductIndexStore.WriteOutcome;
import com.example.smartmall.search.domain.ProductOutboxClaim;
import com.example.smartmall.search.application.ProductOutboxCompletionService;
import com.example.smartmall.catalog.application.ProductSearchVersionService;
import com.example.smartmall.catalog.infrastructure.JdbcProductSearchVersionRepository;
import com.example.smartmall.search.infrastructure.JdbcProductOutboxRepository;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.TransactionDefinition;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real MySQL leases and transactions; developer volumes and credentials are never used. */
@Testcontainers
class ProductOutboxRepositoryIT {
    private static final long FIRST = 88070001L;
    private static final long SECOND = FIRST + 1;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 12, 12, 0);

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("product_outbox_it").withUsername("outbox_test").withPassword("test_password")
            .withCommand("--log-bin-trust-function-creators=1");
    private static JdbcTemplate jdbc;
    private static TransactionTemplate tx;
    private static JdbcProductOutboxRepository repository;
    private static ProductOutboxCompletionService completion;

    @BeforeAll
    static void setup() throws Exception {
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").placeholderReplacement(false).target("9")
                .cleanDisabled(true).load().migrate();
        try (var connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(Path.of("../deploy/seed/catalog-demo.sql")));
        }
        var dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        int existingEvents = jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event", Integer.class);
        var latest = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .placeholderReplacement(false).cleanDisabled(true).load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(6);
        assertThat(latest.migrate().migrationsExecuted).isZero();
        assertThat(jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success = 1 "
                + "AND version IN ('10','11','12','13','14','15') ORDER BY installed_rank", String.class))
                .containsExactly("10", "11", "12", "13", "14", "15");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event", Integer.class)).isEqualTo(existingEvents);
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        repository = new JdbcProductOutboxRepository(jdbc);
        completion = new ProductOutboxCompletionService(repository,
                new ProductSearchVersionService(new JdbcProductSearchVersionRepository(jdbc)));
    }

    @BeforeEach
    void reset() {
        jdbc.execute("DROP TRIGGER IF EXISTS fail_product_index_job_insert");
        jdbc.execute("DROP TRIGGER IF EXISTS fail_product_index_job_update");
        jdbc.update("DELETE FROM ops_index_job WHERE job_type IN ('PRODUCT_UPSERT','PRODUCT_DELETE')");
        jdbc.update("DELETE FROM ops_outbox_event WHERE id IN (88970001,88970002)");
        jdbc.update("""
                UPDATE ops_outbox_event SET status = 'PUBLISHED', retry_count = 0,
                  lease_owner = NULL, lease_token = NULL, lease_until = NULL, heartbeat_at = NULL,
                  processed_at = NULL, last_error = NULL
                """);
        jdbc.update("UPDATE ops_outbox_event SET status = 'NEW', next_attempt_at = ? WHERE id = ?", NOW, FIRST);
        jdbc.update("UPDATE mall_product SET version = 2, search_version = 0 WHERE id = 88010001");
    }

    @Test
    void newEventAndIndexJobAreClaimedExactlyOnce() {
        var claim = claim("worker-a", NOW).getFirst();
        assertThat(claim.outboxId()).isEqualTo(FIRST);
        assertThat(claim.aggregateVersion()).isEqualTo(2);
        assertThat(claim.retryCount()).isZero();
        assertThat(claim.leaseToken()).hasSize(36);
        assertThat(status(FIRST)).isEqualTo("PROCESSING");
        assertThat(jobStatus(claim)).isEqualTo("RUNNING");
        assertThat(claim("worker-b", NOW)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job", Integer.class)).isEqualTo(1);
    }

    @Test
    void expiredLeaseIsFencedEvenWhenTheSameWorkerNameIsReused() {
        var old = claim("same-worker", NOW).getFirst();
        var current = claim("same-worker", NOW.plusSeconds(61)).getFirst();
        assertThat(current.leaseToken()).isNotEqualTo(old.leaseToken());
        assertThat(current.jobId()).isEqualTo(old.jobId());
        assertThat(current.retryCount()).isEqualTo(1);
        assertThat(heartbeat(old, "same-worker", NOW.plusSeconds(62))).isFalse();
        assertThat(fail(old, "same-worker", ProductIndexFailure.INDEX_UNAVAILABLE, NOW.plusSeconds(62))).isFalse();
        assertThat(heartbeat(current, "same-worker", NOW.plusSeconds(62))).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job", Integer.class)).isEqualTo(1);
    }

    @Test
    void heartbeatRequiresCurrentUnexpiredOwnerAndToken() {
        var claim = claim("worker-a", NOW).getFirst();
        assertThat(heartbeat(claim, "worker-b", NOW.plusSeconds(1))).isFalse();
        assertThat(heartbeat(claim, "worker-a", NOW.plusSeconds(10))).isTrue();
        assertThat(heartbeat(claim, "worker-a", NOW.plusSeconds(70))).isFalse();
        assertThat(jdbc.queryForObject("SELECT lease_until FROM ops_outbox_event WHERE id = ?",
                LocalDateTime.class, FIRST)).isEqualTo(NOW.plusSeconds(70));
    }

    @Test
    void transientFailureWaitsThenReusesJobAndStopsAfterThreeRetries() {
        LocalDateTime now = NOW;
        for (int retry = 0; retry <= 3; retry++) {
            var claim = claim("worker", now).getFirst();
            assertThat(claim.retryCount()).isEqualTo(retry);
            assertThat(fail(claim, "worker", ProductIndexFailure.INDEX_UNAVAILABLE, now.plusSeconds(1))).isTrue();
            if (retry < 3) {
                assertThat(status(FIRST)).isEqualTo("RETRY_WAIT");
                assertThat(jobStatus(claim)).isEqualTo("RETRY_WAIT");
                assertThat(claim("early", now.plusSeconds(29))).isEmpty();
            } else {
                assertThat(status(FIRST)).isEqualTo("DEAD");
                assertThat(jobStatus(claim)).isEqualTo("FAILED");
            }
            now = now.plusSeconds(32);
        }
        assertThat(claim("worker", now)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job", Integer.class)).isEqualTo(1);
    }

    @Test
    void quotaFailureIsTerminalAndPersistsOnlyAnAllowedConstant() {
        var claim = claim("worker", NOW).getFirst();
        assertThat(fail(claim, "worker", ProductIndexFailure.MODEL_QUOTA_EXHAUSTED, NOW.plusSeconds(1))).isTrue();
        assertThat(status(FIRST)).isEqualTo("DEAD");
        assertThat(jobStatus(claim)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT last_error FROM ops_outbox_event WHERE id = ?",
                String.class, FIRST)).isEqualTo("MODEL_QUOTA_EXHAUSTED");
        assertThat(jdbc.queryForObject("SELECT error_message FROM ops_index_job WHERE id = ?",
                String.class, claim.jobId())).isNull();
        assertThat(claim("worker", NOW.plusDays(1))).isEmpty();
    }

    @Test
    void repeatedCrashesAreBoundedAndLegacyNullLeaseCanBeRecovered() {
        jdbc.update("UPDATE ops_outbox_event SET status = 'PROCESSING' WHERE id = ?", FIRST);
        var current = claim("worker", NOW).getFirst();
        assertThat(current.retryCount()).isEqualTo(1);
        for (int retry = 2; retry <= 3; retry++) {
            current = claim("worker", NOW.plusSeconds(61L * (retry - 1))).getFirst();
            assertThat(current.retryCount()).isEqualTo(retry);
        }
        assertThat(claim("worker", NOW.plusSeconds(183))).isEmpty();
        assertThat(status(FIRST)).isEqualTo("DEAD");
        assertThat(jobStatus(current)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT last_error FROM ops_outbox_event WHERE id = ?",
                String.class, FIRST)).isEqualTo("LEASE_EXPIRED");
    }

    @Test
    void jobInsertFailureRollsBackEventClaim() {
        jdbc.execute("""
                CREATE TRIGGER fail_product_index_job_insert BEFORE INSERT ON ops_index_job
                FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test failure'
                """);
        try {
            assertThatThrownBy(() -> claim("worker", NOW)).isInstanceOf(RuntimeException.class);
            assertThat(status(FIRST)).isEqualTo("NEW");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job", Integer.class)).isZero();
        } finally { jdbc.execute("DROP TRIGGER fail_product_index_job_insert"); }
    }

    @Test
    void jobUpdateFailureRollsBackHeartbeatAndFailureTransitions() {
        var claim = claim("worker", NOW).getFirst();
        jdbc.execute("""
                CREATE TRIGGER fail_product_index_job_update BEFORE UPDATE ON ops_index_job
                FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test failure'
                """);
        try {
            assertThatThrownBy(() -> heartbeat(claim, "worker", NOW.plusSeconds(10)))
                    .isInstanceOf(RuntimeException.class);
            assertThat(jdbc.queryForObject("SELECT lease_until FROM ops_outbox_event WHERE id = ?",
                    LocalDateTime.class, FIRST)).isEqualTo(NOW.plusSeconds(60));
            assertThatThrownBy(() -> fail(claim, "worker", ProductIndexFailure.INDEX_UNAVAILABLE, NOW.plusSeconds(10)))
                    .isInstanceOf(RuntimeException.class);
            assertThat(status(FIRST)).isEqualTo("PROCESSING");
            assertThat(jobStatus(claim)).isEqualTo("RUNNING");
        } finally { jdbc.execute("DROP TRIGGER fail_product_index_job_update"); }
    }

    @Test
    void competingWorkersSkipLockedRowsWithoutClaimingTheSameEvent() throws Exception {
        jdbc.update("UPDATE ops_outbox_event SET status = 'NEW' WHERE id = ?", SECOND);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstWorker = executor.submit(() -> tx.execute(status -> {
                var rows = repository.claimBatch("worker-a", 1, 3, NOW, NOW.plusSeconds(60));
                locked.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("test release timeout");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt(); throw new IllegalStateException(exception);
                }
                return rows;
            }));
            try {
                assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
                var second = executor.submit(() -> claim("worker-b", NOW)).get(10, TimeUnit.SECONDS);
                assertThat(second).singleElement().satisfies(value -> assertThat(value.outboxId()).isEqualTo(SECOND));
            } finally { release.countDown(); }
            assertThat(firstWorker.get(10, TimeUnit.SECONDS)).singleElement()
                    .satisfies(value -> assertThat(value.outboxId()).isEqualTo(FIRST));
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job", Integer.class)).isEqualTo(2);
    }

    @Test
    void neverConsumesOrderOrKnowledgeEvents() {
        jdbc.update("""
                INSERT INTO ops_outbox_event (id, event_id, aggregate_type, aggregate_id,
                  aggregate_version, event_type, payload_json)
                VALUES (88970001, '01KPRODUCTITORDER000000000', 'ORDER', 88010001, 1, 'ORDER_CREATED', '{}'),
                  (88970002, '01KPRODUCTITKNOW0000000000', 'KNOWLEDGE', 88010001, 1, 'KNOWLEDGE_PUBLISHED', '{}')
                """);
        assertThat(claim("worker", NOW)).singleElement().satisfies(value -> assertThat(value.outboxId()).isEqualTo(FIRST));
        assertThat(status(88970001)).isEqualTo("NEW");
        assertThat(status(88970002)).isEqualTo("NEW");
    }

    @Test
    void confirmedWriteAtomicallyCompletesJobAndProjectionWithoutChangingBusinessTimestamp() {
        var claim = claim("worker", LocalDateTime.now(ZoneOffset.UTC)).getFirst();
        var original = jdbc.queryForObject("SELECT updated_at FROM mall_product WHERE id = 88010001", LocalDateTime.class);
        confirm(claim, 2, WriteOutcome.APPLIED);
        assertThat(status(FIRST)).isEqualTo("PUBLISHED");
        assertThat(jobStatus(claim)).isEqualTo("SUCCEEDED");
        assertThat(jdbc.queryForObject("SELECT stage FROM ops_index_job WHERE id = ?", String.class, claim.jobId()))
                .isEqualTo("DONE");
        assertThat(jdbc.queryForObject("SELECT progress_percent FROM ops_index_job WHERE id = ?",
                Integer.class, claim.jobId())).isEqualTo(100);
        assertThat(searchVersion()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT version FROM mall_product WHERE id = 88010001", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT updated_at FROM mall_product WHERE id = 88010001", LocalDateTime.class))
                .isEqualTo(original);
        assertThatThrownBy(() -> confirm(claim, 2, WriteOutcome.REPLAYED)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void delayedReplayCannotDecreaseConfirmedVersion() {
        jdbc.update("UPDATE mall_product SET version = 5, search_version = 5 WHERE id = 88010001");
        var claim = claim("worker", LocalDateTime.now(ZoneOffset.UTC)).getFirst();
        confirm(claim, 2, WriteOutcome.REPLAYED);
        assertThat(searchVersion()).isEqualTo(5);
        assertThat(status(FIRST)).isEqualTo("PUBLISHED");
    }

    @Test
    void newerEsDocumentDoesNotInventItsCatalogConfirmationVersion() {
        var claim = claim("worker", LocalDateTime.now(ZoneOffset.UTC)).getFirst();
        confirm(claim, 2, WriteOutcome.STALE);
        assertThat(searchVersion()).isZero();
        assertThat(status(FIRST)).isEqualTo("PUBLISHED");
        assertThat(jobStatus(claim)).isEqualTo("SUCCEEDED");
    }

    @Test
    void impossibleVersionAndReclaimedLeaseCannotConfirm() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        var old = claim("worker", now).getFirst();
        assertThatThrownBy(() -> confirm(old, 9, WriteOutcome.APPLIED)).isInstanceOf(IllegalStateException.class);
        assertThat(status(FIRST)).isEqualTo("PROCESSING");
        assertThat(searchVersion()).isZero();
        jdbc.update("UPDATE ops_outbox_event SET lease_until = ? WHERE id = ?", now.minusSeconds(1), FIRST);
        jdbc.update("UPDATE ops_index_job SET lease_until = ? WHERE id = ?", now.minusSeconds(1), old.jobId());
        var current = claim("worker", now).getFirst();
        assertThatThrownBy(() -> confirm(old, 2, WriteOutcome.APPLIED)).isInstanceOf(IllegalStateException.class);
        assertThat(searchVersion()).isZero();
        confirm(current, 2, WriteOutcome.APPLIED);
        assertThat(searchVersion()).isEqualTo(2);
    }

    @Test
    void jobCompletionFailureRollsBackProjectionAndEventTogether() {
        var claim = claim("worker", LocalDateTime.now(ZoneOffset.UTC)).getFirst();
        jdbc.execute("""
                CREATE TRIGGER fail_product_index_job_update BEFORE UPDATE ON ops_index_job
                FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test failure'
                """);
        try {
            assertThatThrownBy(() -> confirm(claim, 2, WriteOutcome.APPLIED)).isInstanceOf(RuntimeException.class);
            assertThat(searchVersion()).isZero();
            assertThat(status(FIRST)).isEqualTo("PROCESSING");
            assertThat(jobStatus(claim)).isEqualTo("RUNNING");
        } finally { jdbc.execute("DROP TRIGGER fail_product_index_job_update"); }
    }

    private void confirm(ProductOutboxClaim claim, long version, WriteOutcome outcome) {
        tx.executeWithoutResult(status -> completion.confirm(claim, "worker", version, outcome));
    }

    private long searchVersion() {
        return jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id = 88010001", Long.class);
    }

    private List<ProductOutboxClaim> claim(String worker, LocalDateTime now) {
        return tx.execute(status -> repository.claimBatch(worker, 10, 3, now, now.plusSeconds(60)));
    }

    private boolean heartbeat(ProductOutboxClaim claim, String worker, LocalDateTime now) {
        return Boolean.TRUE.equals(tx.execute(status -> repository.heartbeat(claim, worker, now, now.plusSeconds(60))));
    }

    private boolean fail(ProductOutboxClaim claim, String worker, ProductIndexFailure failure, LocalDateTime now) {
        return Boolean.TRUE.equals(tx.execute(status -> repository.fail(claim, worker, failure, now, now.plusSeconds(30))));
    }

    private String status(long eventId) {
        return jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = ?", String.class, eventId);
    }

    private String jobStatus(ProductOutboxClaim claim) {
        return jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?", String.class, claim.jobId());
    }
}
