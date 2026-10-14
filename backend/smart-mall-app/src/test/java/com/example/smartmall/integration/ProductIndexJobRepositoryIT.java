package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.search.infrastructure.JdbcProductIndexJobRepository;
import com.example.smartmall.search.domain.ProductIndexJobQuery;
import com.example.smartmall.search.domain.ProductIndexJobSummary;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.HexFormat;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** MySQL contract tests for product index-job filtering and atomic retry admission. */
@Testcontainers
class ProductIndexJobRepositoryIT {

    private static final long EVENT_ID = 88980001L;
    private static final long JOB_ID = 88980002L;
    private static final long NULL_OUTBOX_JOB_ID = 88980003L;
    private static final long PRODUCT_ID = 88010001L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 13, 12, 0);

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_product_job_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    private static JdbcTemplate jdbc;
    private static TransactionTemplate tx;
    private static JdbcProductIndexJobRepository repository;

    @BeforeAll
    static void migrateAndSeed() throws Exception {
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").placeholderReplacement(false)
                .cleanDisabled(true).load().migrate();
        try (var connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            ScriptUtils.executeSqlScript(connection,
                    new FileSystemResource(Path.of("../deploy/seed/catalog-demo.sql")));
            ScriptUtils.executeSqlScript(connection,
                    new FileSystemResource(Path.of("../deploy/seed/knowledge-demo.sql")));
        }
        var dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        repository = new JdbcProductIndexJobRepository(jdbc);
    }

    @BeforeEach
    void resetFixtures() {
        jdbc.execute("DROP TRIGGER IF EXISTS fail_product_index_job_retry_update");
        jdbc.update("DELETE FROM ops_index_job WHERE id IN (?, ?)", JOB_ID, NULL_OUTBOX_JOB_ID);
        jdbc.update("DELETE FROM ops_outbox_event WHERE id = ?", EVENT_ID);
        jdbc.update("""
                INSERT INTO ops_outbox_event
                  (id, event_id, aggregate_type, aggregate_id, aggregate_version, event_type,
                   payload_json, status, retry_count, next_attempt_at)
                VALUES (?, ?, 'PRODUCT', ?, 99, 'PRODUCT_UPSERT', JSON_OBJECT(),
                        'DEAD', 1, ?)
                """, EVENT_ID, "01K80000000000000000000001", PRODUCT_ID, NOW);
        jdbc.update("""
                INSERT INTO ops_index_job
                  (id, job_no, idempotency_key, job_type, product_id, outbox_event_id,
                   stage, status, progress_percent, retry_count, max_retry, target_version,
                   error_code, created_at, updated_at)
                VALUES (?, ?, UNHEX(?), 'PRODUCT_UPSERT', ?, ?, 'WRITE_ES', 'FAILED',
                        70, 1, 3, 99, 'INDEX_UNAVAILABLE', ?, ?)
                """, JOB_ID, "PI-PRODUCT-JOB-IT", sha256("product-job-it"), PRODUCT_ID,
                EVENT_ID, NOW, NOW);
        jdbc.update("""
                INSERT INTO ops_index_job
                  (id, job_no, idempotency_key, job_type, product_id, outbox_event_id,
                   stage, status, progress_percent, retry_count, max_retry, target_version,
                   created_at, updated_at)
                VALUES (?, ?, UNHEX(?), 'PRODUCT_UPSERT', ?, NULL, 'PENDING', 'PENDING',
                        0, 0, 3, NULL, ?, ?)
                """, NULL_OUTBOX_JOB_ID, "PI-PRODUCT-JOB-NULL", sha256("product-job-null"),
                PRODUCT_ID, NOW, NOW);
    }

    @AfterAll
    static void cleanup() {
        if (jdbc != null) {
            jdbc.update("DELETE FROM ops_index_job WHERE id IN (?, ?)", JOB_ID, NULL_OUTBOX_JOB_ID);
            jdbc.update("DELETE FROM ops_outbox_event WHERE id = ?", EVENT_ID);
        }
    }

    @Test
    void listsOnlyProductJobsAndMapsNullableFields() {
        var page = repository.findPage(new ProductIndexJobQuery(null, null, null, null, 1, 20));

        assertThat(page.total()).isEqualTo(2);
        assertThat(page.items()).extracting(ProductIndexJobSummary::id)
                .containsExactly(NULL_OUTBOX_JOB_ID, JOB_ID);
        var nullable = page.items().stream().filter(job -> job.id() == NULL_OUTBOX_JOB_ID)
                .findFirst().orElseThrow();
        assertThat(nullable.outboxEventId()).isNull();
        assertThat(nullable.targetVersion()).isNull();
        var linked = page.items().stream().filter(job -> job.id() == JOB_ID)
                .findFirst().orElseThrow();
        assertThat(linked.targetVersion()).isEqualTo(99L);
    }

    @Test
    void filtersByProductStatusStageAndExcludesKnowledgeJobs() {
        assertThat(repository.findPage(new ProductIndexJobQuery(
                PRODUCT_ID, "PRODUCT_UPSERT", "FAILED", "WRITE_ES", 1, 20)).total()).isEqualTo(1);
        assertThat(repository.findPage(new ProductIndexJobQuery(
                PRODUCT_ID, null, "PENDING", null, 1, 20)).total()).isEqualTo(1);
        jdbc.update("""
                INSERT INTO ops_index_job
                  (id, job_no, idempotency_key, job_type, knowledge_version_id,
                   stage, status, progress_percent, retry_count, max_retry, created_at, updated_at)
                VALUES (88980004, 'PI-KNOWLEDGE-JOB-IT', UNHEX(?), 'KNOWLEDGE_INDEX',
                        88042002, 'PARSE', 'FAILED', 20, 1, 3, ?, ?)
                """, sha256("knowledge-job-it"), NOW, NOW);
        try {
            assertThat(repository.findPage(new ProductIndexJobQuery(
                    null, null, null, null, 1, 20)).items())
                    .extracting(ProductIndexJobSummary::id).doesNotContain(88980004L);
        } finally {
            jdbc.update("DELETE FROM ops_index_job WHERE id = 88980004");
        }
    }

    @Test
    void retryUpdatesJobAndOutboxTogether() {
        boolean updated = tx.execute(status -> repository.scheduleRetry(
                JOB_ID, 1, NOW.plusSeconds(30)));

        assertThat(updated).isTrue();
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?",
                String.class, JOB_ID)).isEqualTo("RETRY_WAIT");
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id = ?",
                Integer.class, JOB_ID)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = ?",
                String.class, EVENT_ID)).isEqualTo("RETRY_WAIT");
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_outbox_event WHERE id = ?",
                Integer.class, EVENT_ID)).isEqualTo(2);
    }

    @Test
    void failedOutboxCasDoesNotLeaveJobUpdated() {
        jdbc.execute("""
                CREATE TRIGGER fail_product_index_job_retry_update
                BEFORE UPDATE ON ops_outbox_event
                FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test retry failure'
                """);
        try {
            assertThatThrownBy(() -> tx.executeWithoutResult(status ->
                    repository.scheduleRetry(JOB_ID, 1, NOW.plusSeconds(30))))
                    .isInstanceOf(RuntimeException.class);
            assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?",
                    String.class, JOB_ID)).isEqualTo("FAILED");
            assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id = ?",
                    Integer.class, JOB_ID)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = ?",
                    String.class, EVENT_ID)).isEqualTo("DEAD");
        } finally {
            jdbc.execute("DROP TRIGGER IF EXISTS fail_product_index_job_retry_update");
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required", exception);
        }
    }
}
