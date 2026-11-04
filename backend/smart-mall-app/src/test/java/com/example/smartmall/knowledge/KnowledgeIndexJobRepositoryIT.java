package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobQuery;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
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
class KnowledgeIndexJobRepositoryIT {

    private static final long JOB_ID = 88146004L;
    private static final long VERSION_ID = 88146003L;
    private static JdbcTemplate jdbc;
    private static JdbcKnowledgeIndexJobRepository repository;

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_knowledge_job_query_it")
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
        jdbc.update("""
                INSERT INTO ai_knowledge_version
                    (id, source_id, version_no, file_id, content_hash, status)
                VALUES (?, 88041001, 3, 88031002, UNHEX(SHA2('query-it-version', 256)), 'FAILED')
                """, VERSION_ID);
        jdbc.update("""
                INSERT INTO ops_index_job
                    (id, job_no, idempotency_key, job_type, knowledge_version_id,
                     stage, status, progress_percent, retry_count, max_retry, error_code, requested_by)
                VALUES (?, ?, UNHEX(?), 'KNOWLEDGE_INDEX', ?, 'PARSE', 'FAILED', 20, 1, 3,
                        'DOCUMENT_PARSE_FAILED', ?)
                """, JOB_ID, "KB-QUERY-IT-004",
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                VERSION_ID, 88000001L);
        repository = new JdbcKnowledgeIndexJobRepository(jdbc);
    }

    @AfterAll
    static void cleanup() {
        if (jdbc != null) {
            jdbc.update("DELETE FROM ops_index_job WHERE id = ?", JOB_ID);
            jdbc.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        }
    }

    @AfterEach
    void resetFailedJob() {
        jdbc.update("""
                UPDATE ops_index_job
                   SET stage = 'PARSE', status = 'FAILED', progress_percent = 20,
                       knowledge_version_id = ?, retry_count = 1, next_retry_at = NULL,
                       error_code = 'DOCUMENT_PARSE_FAILED', finished_at = NULL,
                       lease_owner = NULL, lease_until = NULL, heartbeat_at = NULL
                 WHERE id = ?
                """, VERSION_ID, JOB_ID);
        jdbc.update("UPDATE ai_knowledge_version SET status = 'FAILED' WHERE id = ?", VERSION_ID);
    }

    @Test
    void findsKnowledgeIndexJobWithVersionAndStatusFilters() {
        KnowledgeIndexJobPage page = repository.findPage(new KnowledgeIndexJobQuery(
                VERSION_ID, "FAILED", "PARSE", 1, 20));

        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items()).singleElement().satisfies(job -> {
            assertThat(job.id()).isEqualTo(JOB_ID);
            assertThat(job.jobNo()).isEqualTo("KB-QUERY-IT-004");
            assertThat(job.versionId()).isEqualTo(VERSION_ID);
            assertThat(job.progressPercent()).isEqualTo(20);
            assertThat(job.errorCode()).isEqualTo("DOCUMENT_PARSE_FAILED");
        });
    }

    @Test
    void excludesNonKnowledgeIndexJobs() {
        jdbc.update("""
                INSERT INTO ops_index_job
                    (id, job_no, idempotency_key, job_type, product_id, stage, status, requested_by)
                VALUES (?, ?, UNHEX(?), 'PRODUCT_UPSERT', ?, 'PENDING', 'PENDING', ?)
                """, JOB_ID + 1, "KB-QUERY-IT-PRODUCT",
                "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789",
                88010001L, 88000001L);
        try {
            KnowledgeIndexJobPage page = repository.findPage(new KnowledgeIndexJobQuery(
                    null, null, null, 1, 100));
            assertThat(page.items()).extracting(job -> job.id()).contains(JOB_ID)
                    .doesNotContain(JOB_ID + 1);
        } finally {
            jdbc.update("DELETE FROM ops_index_job WHERE id = ?", JOB_ID + 1);
        }
    }

    @Test
    void findsDetailOnlyForVisibleKnowledgeIndexJob() {
        KnowledgeIndexJobSummary detail = repository.findDetail(JOB_ID);

        assertThat(detail).isNotNull();
        assertThat(detail.id()).isEqualTo(JOB_ID);
        assertThat(detail.status()).isEqualTo("FAILED");
        assertThat(repository.findDetail(JOB_ID + 999_999L)).isNull();
    }

    @Test
    void advancesStageWithCompareAndSetAndRejectsStaleStage() {
        LocalDateTime now = LocalDateTime.of(2026, 10, 10, 12, 0);
        jdbc.update("""
                UPDATE ops_index_job
                   SET stage = 'PENDING', status = 'RUNNING', progress_percent = 0,
                       lease_owner = 'worker-a', lease_until = ?, heartbeat_at = ?,
                       finished_at = NULL
                 WHERE id = ?
                """, now.plusSeconds(60), now, JOB_ID);

        assertThat(repository.advanceStage(JOB_ID, "worker-a", KnowledgeIndexStage.PENDING,
                KnowledgeIndexStage.PARSE, 15, now)).isTrue();
        assertThat(repository.advanceStage(JOB_ID, "worker-b", KnowledgeIndexStage.PENDING,
                KnowledgeIndexStage.SPLIT, 35, now)).isFalse();
        assertThat(jdbc.queryForObject("SELECT stage FROM ops_index_job WHERE id = ?",
                String.class, JOB_ID)).isEqualTo("PARSE");
        assertThat(jdbc.queryForObject("SELECT progress_percent FROM ops_index_job WHERE id = ?",
                Integer.class, JOB_ID)).isEqualTo(15);
    }

    @Test
    void schedulesRetryWithCompareAndSetAndRejectsSecondAttempt() {
        var nextRetryAt = java.time.LocalDateTime.of(2026, 10, 9, 12, 0);

        assertThat(repository.scheduleRetry(JOB_ID, 1, nextRetryAt)).isTrue();
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?",
                String.class, JOB_ID)).isEqualTo("RETRY_WAIT");
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id = ?",
                Integer.class, JOB_ID)).isEqualTo(2);
        assertThat(repository.scheduleRetry(JOB_ID, 1, nextRetryAt)).isFalse();
    }

    @Test
    void claimsPendingJobAndRenewsOnlyForCurrentWorker() {
        LocalDateTime now = LocalDateTime.of(2026, 10, 10, 12, 0);
        jdbc.update("""
                UPDATE ops_index_job
                   SET stage = 'PARSE', status = 'PENDING', next_retry_at = NULL,
                       finished_at = NULL, lease_owner = NULL, lease_until = NULL,
                       heartbeat_at = NULL
                 WHERE id = ?
                """, JOB_ID);

        var claims = repository.claimBatch("worker-a", 10, now, now.plusSeconds(60));

        assertThat(claims).singleElement().satisfies(claim -> {
            assertThat(claim.id()).isEqualTo(JOB_ID);
            assertThat(claim.stage()).isEqualTo(KnowledgeIndexStage.PARSE);
            assertThat(claim.leaseUntil()).isEqualTo(now.plusSeconds(60));
        });
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?",
                String.class, JOB_ID)).isEqualTo("RUNNING");
        assertThat(repository.heartbeat(JOB_ID, "worker-a", now.plusSeconds(10),
                now.plusSeconds(70))).isTrue();
        assertThat(repository.heartbeat(JOB_ID, "worker-b", now.plusSeconds(11),
                now.plusSeconds(71))).isFalse();
    }

    @Test
    void reclaimsExpiredRunningLease() {
        LocalDateTime now = LocalDateTime.of(2026, 10, 10, 12, 0);
        jdbc.update("""
                UPDATE ops_index_job
                   SET stage = 'SPLIT', status = 'RUNNING', next_retry_at = NULL,
                       lease_owner = 'dead-worker', lease_until = ?, heartbeat_at = ?,
                       finished_at = NULL
                 WHERE id = ?
                """, now.minusSeconds(1), now.minusSeconds(30), JOB_ID);

        var claims = repository.claimBatch("worker-b", 1, now, now.plusSeconds(60));

        assertThat(claims).singleElement().satisfies(claim ->
                {
                    assertThat(claim.stage()).isEqualTo(KnowledgeIndexStage.SPLIT);
                    assertThat(claim.retryCount()).isEqualTo(2);
                });
        assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id = ?",
                String.class, JOB_ID)).isEqualTo("worker-b");
    }

    @Test
    void neverClaimsPublishedActiveVersion() {
        LocalDateTime now = LocalDateTime.of(2026, 10, 11, 12, 0);
        // Use the existing published seed as an explicit negative case. Worker
        // lifecycle tests above use their own unpublished version instead.
        jdbc.update("""
                UPDATE ops_index_job SET knowledge_version_id = 88042002,
                    status = 'PENDING', stage = 'PARSE'
                WHERE id = ?
                """, JOB_ID);
        assertThat(repository.claimBatch("active-version-worker", 10, now, now.plusSeconds(60)))
                .isEmpty();
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id = 88042002",
                String.class)).isEqualTo("ACTIVE");
    }

    @Test
    void doesNotClaimPendingJobForDisabledKnowledgeSource() {
        LocalDateTime now = LocalDateTime.of(2026, 10, 11, 12, 0);
        jdbc.update("UPDATE ai_knowledge_source SET status = 'DISABLED' WHERE id = ?", 88041001L);
        try {
            jdbc.update("""
                    UPDATE ops_index_job
                       SET stage = 'PARSE', status = 'PENDING', next_retry_at = NULL,
                           finished_at = NULL, lease_owner = NULL, lease_until = NULL,
                           heartbeat_at = NULL
                     WHERE id = ?
                    """, JOB_ID);

            assertThat(repository.claimBatch("worker-disabled", 10, now, now.plusSeconds(60)))
                    .isEmpty();
            assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?",
                    String.class, JOB_ID)).isEqualTo("PENDING");
        } finally {
            jdbc.update("UPDATE ai_knowledge_source SET status = 'ENABLED' WHERE id = ?", 88041001L);
        }
    }

    @Test
    void retryRejectsDisabledAndDeletedSources() {
        var next = LocalDateTime.of(2026,10,28,12,0);
        jdbc.update("UPDATE ai_knowledge_source SET status='DISABLED' WHERE id=88041001");
        try {
            assertThat(repository.scheduleRetry(JOB_ID,1,next)).isFalse();
            jdbc.update("UPDATE ai_knowledge_source SET status='ENABLED',deleted_at=UTC_TIMESTAMP(3) WHERE id=88041001");
            assertThat(repository.findRetryState(JOB_ID)).isNull();
            assertThat(repository.scheduleRetry(JOB_ID,1,next)).isFalse();
        } finally {
            jdbc.update("UPDATE ai_knowledge_source SET status='ENABLED',deleted_at=NULL WHERE id=88041001");
        }
    }

    @Test
    void retryRejectsPublishedVersionAndDoneStage() {
        var next = LocalDateTime.of(2026,10,28,12,0);
        jdbc.update("UPDATE ops_index_job SET knowledge_version_id=88042002 WHERE id=?", JOB_ID);
        assertThat(repository.scheduleRetry(JOB_ID,1,next)).isFalse();
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=88042002",String.class)).isEqualTo("ACTIVE");
        jdbc.update("UPDATE ops_index_job SET knowledge_version_id=?,stage='DONE' WHERE id=?", VERSION_ID,JOB_ID);
        assertThat(repository.scheduleRetry(JOB_ID,1,next)).isFalse();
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
