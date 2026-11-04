package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobCompletionService;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.knowledge.infrastructure.*;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.*;

/** Only synthetic rows in a disposable MySQL container; existing project databases are untouched. */
@Testcontainers
class KnowledgeIndexJobCompletionIT {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("knowledge_completion_it").withUsername("test").withPassword("test");
    static JdbcTemplate jdbc;
    static JdbcKnowledgeIndexJobResultRepository results;
    static JdbcKnowledgeIndexJobRepository jobs;
    static KnowledgeIndexJobCompletionService completion;
    static TransactionTemplate tx;
    static final long PUBLISHER=996001L;
    long versionId;
    long jobId;
    LocalDateTime now;
    KnowledgeIndexJobClaim claim;
    List<KnowledgeIndexedChunk> chunks;

    @BeforeAll
    static void prepare() throws Exception {
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        var ds = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(ds);
        for (String seed : List.of("catalog-demo.sql", "knowledge-demo.sql")) {
            var path = Path.of("deploy/seed", seed);
            if (!Files.exists(path)) path = Path.of("../deploy/seed", seed);
            try (Connection connection = ds.getConnection()) {
                ScriptUtils.executeSqlScript(connection, new FileSystemResource(path));
            }
        }
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (996001,'completion_publisher','!synthetic-not-a-login','Synthetic publisher','ACTIVE')");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 996001,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        results = new JdbcKnowledgeIndexJobResultRepository(jdbc);
        jobs = new JdbcKnowledgeIndexJobRepository(jdbc);
        completion = new KnowledgeIndexJobCompletionService(results,
                new JdbcKnowledgeChunkWriteRepository(jdbc), Clock.systemUTC());
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
    }

    @BeforeEach
    void insertJob() {
        versionId = IdWorker.getId();
        jobId = IdWorker.getId();
        now = LocalDateTime.now(ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO ai_knowledge_version
                    (id, source_id, version_no, file_id, content_hash, status)
                VALUES (?, 88041001, ?, 88031001, UNHEX(SHA2(?, 256)), 'INDEXING')
                """, versionId, (int) (versionId % 1_000_000_000), "completion-" + versionId);
        jdbc.update("""
                INSERT INTO ops_index_job
                    (id, job_no, idempotency_key, job_type, knowledge_version_id, stage,
                     status, lease_owner, lease_until, started_at)
                VALUES (?, ?, UNHEX(SHA2(?, 256)), 'KNOWLEDGE_INDEX', ?, 'VERIFY',
                        'RUNNING', 'owner', ?, ?)
                """, jobId, "KB" + jobId, "job-" + jobId, versionId, now.plusMinutes(2), now);
        claim = new KnowledgeIndexJobClaim(jobId, "KB" + jobId, versionId, KnowledgeIndexStage.VERIFY, 0,
                now.plusMinutes(2));
        chunks = List.of(new KnowledgeIndexedChunk(1, 1, 1, 10, "a".repeat(64), versionId + ":1"));
    }

    @Test
    void verifiedJobFinishesWithoutAutomaticallyPublishingVersion() {
        tx.executeWithoutResult(status -> completion.registerVerified(claim, "owner", 88041001L, chunks));
        assertThat(results.succeed(jobId, versionId, "owner", 1, now)).isFalse();
        jdbc.update("UPDATE ops_index_job SET stage = 'SWITCH_ALIAS' WHERE id = ?", jobId);
        tx.executeWithoutResult(status -> completion.succeed(claim, "owner", 1));
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?", String.class, jobId))
                .isEqualTo("SUCCEEDED");
        assertThat(jdbc.queryForMap("SELECT stage, progress_percent, target_version, lease_owner FROM ops_index_job WHERE id = ?", jobId))
                .containsEntry("stage", "DONE").containsEntry("lease_owner", null);
        assertThat(jdbc.queryForObject("SELECT target_version FROM ops_index_job WHERE id = ?", Long.class, jobId))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, versionId))
                .isEqualTo("INDEXING");
    }

    @Test
    void expiredAndReassignedOwnerCannotRegisterChunksOrChangeTerminalState() {
        jdbc.update("UPDATE ops_index_job SET lease_owner = 'new-owner' WHERE id = ?", jobId);
        assertThatThrownBy(() -> tx.executeWithoutResult(status ->
                completion.registerVerified(claim, "owner", 88041001L, chunks))).isInstanceOf(RuntimeException.class);
        assertThat(results.fail(jobId, versionId, "owner", "FAILED", "safe", now)).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id = ?",
                Integer.class, versionId)).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?", String.class, jobId)).isEqualTo("RUNNING");
    }

    @Test
    void expiredLeaseCannotCompleteEvenWithRegisteredChunks() {
        tx.executeWithoutResult(status -> completion.registerVerified(claim, "owner", 88041001L, chunks));
        jdbc.update("UPDATE ops_index_job SET stage = 'SWITCH_ALIAS', lease_until = ? WHERE id = ?",
                now.minusSeconds(1), jobId);
        assertThat(results.succeed(jobId, versionId, "owner", 1, now)).isFalse();
        assertThat(results.fail(jobId, versionId, "owner", "FAILED", "safe", now)).isFalse();
    }

    @Test
    void failedEmbeddingStageCanBeRetriedWithoutLeavingVersionFailed() {
        jdbc.update("UPDATE ops_index_job SET stage = 'EMBED' WHERE id = ?", jobId);
        assertThat(results.fail(jobId, versionId, "owner", "MODEL_QUOTA_EXHAUSTED", "safe", now)).isTrue();
        assertThat(jobs.scheduleRetry(jobId, 0, now.minusSeconds(1))).isTrue();
        // Other test rows are made ineligible so the assertion checks this specific retry.
        jdbc.update("UPDATE ops_index_job SET lease_until = ? WHERE id <> ? AND status = 'RUNNING'",
                now.plusHours(1), jobId);
        var claimed = tx.execute(status -> jobs.claimBatch("retry-owner", 100, now, now.plusMinutes(1)));
        assertThat(claimed).anySatisfy(retry -> {
            assertThat(retry.id()).isEqualTo(jobId);
            assertThat(retry.stage()).isEqualTo(KnowledgeIndexStage.EMBED);
            assertThat(retry.retryCount()).isEqualTo(1);
        });
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, versionId))
                .isEqualTo("INDEXING");
    }

    @Test
    void dependencyFailureWaitsBeforeRetryAndCanBeClaimedWhenDue() {
        jdbc.update("UPDATE ops_index_job SET stage = 'PARSE' WHERE id = ?", jobId);
        jdbc.update("UPDATE ai_knowledge_version SET status = 'PARSING' WHERE id = ?", versionId);
        assertThat(tx.<Boolean>execute(status -> completion.retryAfterDependencyFailure(
                claim, "owner", "KNOWLEDGE_DEPENDENCY_UNAVAILABLE"))).isTrue();
        assertThat(jdbc.queryForMap("""
                SELECT status, retry_count, lease_owner, finished_at, error_code
                FROM ops_index_job WHERE id = ?
                """, jobId)).containsEntry("status", "RETRY_WAIT")
                .containsEntry("retry_count", 1).containsEntry("lease_owner", null)
                .containsEntry("finished_at", null).containsEntry("error_code", "KNOWLEDGE_DEPENDENCY_UNAVAILABLE");
        LocalDateTime due = jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id = ?",
                LocalDateTime.class, jobId);
        assertThat(due).isAfter(now.plusSeconds(25)).isBefore(now.plusSeconds(40));
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id = ?",
                String.class, versionId)).isEqualTo("FAILED");
        var early = tx.execute(status -> jobs.claimBatch("retry-owner", 100, now, now.plusMinutes(1)));
        assertThat(early).noneMatch(retry -> retry.id() == jobId);
        var ready = tx.execute(status -> jobs.claimBatch("retry-owner", 100, due.plusSeconds(1), due.plusMinutes(1)));
        assertThat(ready).anySatisfy(retry -> {
            assertThat(retry.id()).isEqualTo(jobId);
            assertThat(retry.stage()).isEqualTo(KnowledgeIndexStage.PARSE);
            assertThat(retry.retryCount()).isEqualTo(1);
        });
    }

    @Test
    void exhaustedDependencyRetryBudgetBecomesTerminalWithoutIncreasingCount() {
        jdbc.update("UPDATE ops_index_job SET retry_count = max_retry WHERE id = ?", jobId);
        int exhausted = jdbc.queryForObject("SELECT max_retry FROM ops_index_job WHERE id = ?", Integer.class, jobId);
        var exhaustedClaim = new KnowledgeIndexJobClaim(jobId, claim.jobNo(), versionId, claim.stage(),
                exhausted, claim.leaseUntil());
        assertThat(tx.<Boolean>execute(status -> completion.retryAfterDependencyFailure(
                exhaustedClaim, "owner", "EMBEDDING_UNAVAILABLE"))).isTrue();
        assertThat(jdbc.queryForMap("SELECT status, retry_count, next_retry_at, lease_owner FROM ops_index_job WHERE id = ?", jobId))
                .containsEntry("status", "FAILED").containsEntry("retry_count", exhausted)
                .containsEntry("next_retry_at", null).containsEntry("lease_owner", null);
    }

    @Test
    void expiredOrReassignedLeaseCannotScheduleDependencyRetry() {
        jdbc.update("UPDATE ops_index_job SET lease_until = ? WHERE id = ?", now.minusSeconds(1), jobId);
        assertThat(tx.<Boolean>execute(status -> completion.retryAfterDependencyFailure(
                claim, "owner", "EMBEDDING_UNAVAILABLE"))).isFalse();
        jdbc.update("UPDATE ops_index_job SET lease_owner = 'new-owner', lease_until = ? WHERE id = ?",
                now.plusMinutes(1), jobId);
        assertThat(tx.<Boolean>execute(status -> completion.retryAfterDependencyFailure(
                claim, "owner", "EMBEDDING_UNAVAILABLE"))).isFalse();
        assertThat(jdbc.queryForMap("SELECT status, retry_count, lease_owner FROM ops_index_job WHERE id = ?", jobId))
                .containsEntry("status", "RUNNING").containsEntry("retry_count", 0)
                .containsEntry("lease_owner", "new-owner");
    }

    @Test
    void mismatchedChunkCountPreventsSuccessfulCompletion() {
        tx.executeWithoutResult(status -> completion.registerVerified(claim, "owner", 88041001L, chunks));
        jdbc.update("UPDATE ai_knowledge_version SET chunk_count = 2 WHERE id = ?", versionId);
        jdbc.update("UPDATE ops_index_job SET stage = 'SWITCH_ALIAS' WHERE id = ?", jobId);
        assertThat(results.succeed(jobId, versionId, "owner", 1, now)).isFalse();
    }

    @Test
    void publicationDisableAndRollbackAreAtomicAndAudited() {
        readyForPublication();
        var lifecycle = new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        var snapshot = lifecycle.findPublication(versionId).orElseThrow();
        int expected = snapshot.sourceVersion();
        var published = tx.execute(status -> lifecycle.activate(snapshot, expected, PUBLISHER,
                "01K80000000000000000000031", false, now, consent(versionId,snapshot.sourceVersion(),"PUBLISH")));
        assertThat(published.status()).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("SELECT actor_role_code FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION' AND target_id=?",String.class,Long.toString(versionId))).isEqualTo("PRODUCT_OPERATOR");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id = 88041001 AND status = 'ACTIVE'", Integer.class))
                .isEqualTo(1);
        var disabled = tx.execute(status -> lifecycle.disable(versionId, expected + 1, PUBLISHER,
                "01K80000000000000000000031", now, consent(versionId,expected+1,"DISABLE")));
        assertThat(disabled.status()).isEqualTo("DISABLED");
        assertThat(new JdbcKnowledgeRetrievalScopeRepository(jdbc).findVerifiedActiveVersionIds("88041001", null, 100)).isEmpty();
        var rollback = lifecycle.findPublication(versionId).orElseThrow();
        tx.executeWithoutResult(status -> lifecycle.activate(rollback, expected + 2, PUBLISHER,
                "01K80000000000000000000031", true, now, consent(versionId,expected+2,"ROLLBACK")));
        assertThat(new JdbcKnowledgeRetrievalScopeRepository(jdbc).findVerifiedActiveVersionIds("88041001", null, 100))
                .containsExactly(Long.toString(versionId));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type = 'AI_KNOWLEDGE_VERSION' AND target_id = ?",
                Integer.class, Long.toString(versionId))).isEqualTo(3);
    }

    @Test
    void auditFailureRollsBackActivationAndSourceVersion() {
        readyForPublication();
        var lifecycle = new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        var snapshot = lifecycle.findPublication(versionId).orElseThrow();
        var activeBefore = jdbc.queryForList("SELECT id FROM ai_knowledge_version WHERE source_id = 88041001 AND status = 'ACTIVE'", Long.class);
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> lifecycle.activate(snapshot, snapshot.sourceVersion(),
                PUBLISHER, "x".repeat(200), false, now, consent(versionId,snapshot.sourceVersion(),"PUBLISH"))))
                .isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForList("SELECT id FROM ai_knowledge_version WHERE source_id = 88041001 AND status = 'ACTIVE'", Long.class))
                .containsExactlyElementsOf(activeBefore);
        assertThat(lifecycle.findPublication(versionId).orElseThrow()).isEqualTo(snapshot);
    }

    @Test
    void stalePublicationCannotReplaceNewerSourceState() {
        readyForPublication();
        var lifecycle = new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        var snapshot = lifecycle.findPublication(versionId).orElseThrow();
        jdbc.update("UPDATE ai_knowledge_source SET version = version + 1 WHERE id = 88041001");
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> lifecycle.activate(snapshot, snapshot.sourceVersion(),
                PUBLISHER, "01K80000000000000000000031", false, now, consent(versionId,snapshot.sourceVersion(),"PUBLISH")))).isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, versionId)).isEqualTo("INDEXING");
    }

    @Test
    void directLifecycleWriteCannotBypassCurrentPublisherAuthority() {
        readyForPublication();
        var lifecycle=new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        var snapshot=lifecycle.findPublication(versionId).orElseThrow();
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> lifecycle.activate(snapshot,snapshot.sourceVersion(),
                88000001L,"01K80000000000000000000031",false,now,consent(versionId,snapshot.sourceVersion(),"PUBLISH"))))
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class)
                .satisfies(e -> assertThat(((com.example.smartmall.shared.error.ApiException)e).errorCode()).isEqualTo(com.example.smartmall.shared.error.ErrorCode.ACCESS_DENIED));
        assertThat(lifecycle.findPublication(versionId).orElseThrow()).isEqualTo(snapshot);
    }

    @Test
    void authorityRevokedAfterSnapshotBlocksDirectTransaction() {
        readyForPublication();
        var lifecycle=new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        var snapshot=lifecycle.findPublication(versionId).orElseThrow();
        jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=?",PUBLISHER);
        try {
            assertThatThrownBy(() -> tx.executeWithoutResult(status -> lifecycle.activate(snapshot,snapshot.sourceVersion(),
                    PUBLISHER,"01K80000000000000000000031",false,now,consent(versionId,snapshot.sourceVersion(),"PUBLISH"))))
                    .isInstanceOf(com.example.smartmall.shared.error.ApiException.class);
            assertThat(lifecycle.findPublication(versionId).orElseThrow()).isEqualTo(snapshot);
        } finally {jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=?",PUBLISHER);}
    }

    @Test
    void directLifecycleCannotApplyMissingOrMismatchedExplicitConsent() {
        readyForPublication();var lifecycle=new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        var snapshot=lifecycle.findPublication(versionId).orElseThrow();
        var consents=java.util.Arrays.asList(null,consent(versionId+1,snapshot.sourceVersion(),"PUBLISH"),
                consent(versionId,snapshot.sourceVersion()+1,"PUBLISH"),consent(versionId,snapshot.sourceVersion(),"ROLLBACK"));
        int before=jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION'",Integer.class);
        for(var confirmation:consents)assertThatThrownBy(()->tx.executeWithoutResult(status->lifecycle.activate(snapshot,snapshot.sourceVersion(),PUBLISHER,"01K80000000000000000000031",false,now,confirmation)))
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class).satisfies(e->assertThat(((com.example.smartmall.shared.error.ApiException)e).errorCode()).isEqualTo(com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED));
        assertThatThrownBy(()->tx.executeWithoutResult(status->lifecycle.disable(versionId,snapshot.sourceVersion(),PUBLISHER,"01K80000000000000000000031",now,null)))
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class);
        assertThat(lifecycle.findPublication(versionId).orElseThrow()).isEqualTo(snapshot);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION'",Integer.class)).isEqualTo(before);
    }

    private com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent consent(long id,int sourceVersion,String action){var op=com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation.valueOf(action);return new com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent(id,sourceVersion,op,op.text(id,sourceVersion),op==com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation.ROLLBACK?"Synthetic verified rollback":null);}
    private void readyForPublication() {
        tx.executeWithoutResult(status -> completion.registerVerified(claim, "owner", 88041001L, chunks));
        jdbc.update("UPDATE ops_index_job SET stage = 'SWITCH_ALIAS' WHERE id = ?", jobId);
        tx.executeWithoutResult(status -> completion.succeed(claim, "owner", 1));
    }

    @Test
    void disablingSourceFencesRunningJobsAndPreventsLateChunkRegistration() {
        var sources = new JdbcKnowledgeSourceRepository(jdbc);
        int expected = jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id = 88041001", Integer.class);
        try {
            tx.executeWithoutResult(status -> {
                assertThat(sources.updateStatus(88041001L, "DISABLED", expected)).isTrue();
                sources.failUnfinishedIndexJobs(88041001L, now);
            });
            assertThat(jdbc.queryForMap("SELECT status, error_code, lease_owner FROM ops_index_job WHERE id = ?", jobId))
                    .containsEntry("status", "FAILED").containsEntry("error_code", "KNOWLEDGE_SOURCE_DISABLED")
                    .containsEntry("lease_owner", null);
            assertThat(jobs.heartbeat(jobId, "owner", now, now.plusMinutes(1))).isFalse();
            assertThatThrownBy(() -> tx.executeWithoutResult(status ->
                    completion.registerVerified(claim, "owner", 88041001L, chunks))).isInstanceOf(RuntimeException.class);
        } finally {
            jdbc.update("UPDATE ai_knowledge_source SET status = 'ENABLED', version = version + 1 WHERE id = 88041001");
        }
    }

    @Test
    void concurrentPublishRequestsCommitExactlyOneActivation() throws Exception {
        readyForPublication();
        var lifecycle = new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        var snapshot = lifecycle.findPublication(versionId).orElseThrow();
        var start = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Boolean> publish = () -> {
                start.await();
                try {
                    tx.executeWithoutResult(status -> lifecycle.activate(snapshot, snapshot.sourceVersion(),
                            PUBLISHER, "01K80000000000000000000031", false, now, consent(versionId,snapshot.sourceVersion(),"PUBLISH")));
                    return true;
                } catch (com.example.smartmall.shared.error.ApiException conflict) {
                    assertThat(conflict.errorCode()).isEqualTo(com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT);
                    return false;
                }
            };
            var first = pool.submit(publish);
            var second = pool.submit(publish);
            start.countDown();
            assertThat(List.of(first.get(10, java.util.concurrent.TimeUnit.SECONDS),
                    second.get(10, java.util.concurrent.TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id = 88041001 AND status = 'ACTIVE'", Integer.class))
                    .isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type = 'AI_KNOWLEDGE_VERSION' AND target_id = ?",
                    Integer.class, Long.toString(versionId))).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
}
