package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobCompletionService;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.knowledge.infrastructure.*;
import java.nio.file.*;
import java.sql.Connection;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.*;

/** Logical expiry boundaries in disposable MySQL, not a process-kill or wall-clock lease test. */
@Testcontainers
class KnowledgeLeaseRecoveryIT {
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(n->false).withDatabaseName("knowledge_lease_recovery_it")
            .withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    static JdbcTemplate jdbc;
    static JdbcKnowledgeIndexJobRepository jobs;
    static JdbcKnowledgeIndexJobResultRepository results;
    static TransactionTemplate tx;
    static final LocalDateTime NOW=LocalDateTime.of(2026,10,26,12,0);
    static final long SOURCE=88041001L;
    long version,job;

    @BeforeAll static void prepare()throws Exception{
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword())
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());
        for(String seed:List.of("catalog-demo.sql","knowledge-demo.sql")){
            Path p=Path.of("deploy/seed",seed);if(!Files.exists(p))p=Path.of("../deploy/seed",seed);
            try(Connection c=ds.getConnection()){ScriptUtils.executeSqlScript(c,new FileSystemResource(p));}
        }
        jdbc=new JdbcTemplate(ds);jobs=new JdbcKnowledgeIndexJobRepository(jdbc);results=new JdbcKnowledgeIndexJobResultRepository(jdbc);
        tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
    }
    @BeforeEach void fixture(){
        version=IdWorker.getId();job=IdWorker.getId();
        jdbc.update("""
                INSERT INTO ai_knowledge_version(id,source_id,version_no,file_id,content_hash,status)
                VALUES (?,?,?,88031001,UNHEX(SHA2(?,256)),'INDEXING')
                """,version,SOURCE,(int)(version%1_000_000_000),"lease-version-"+version);
        jdbc.update("""
                INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,knowledge_version_id,
                    stage,status,retry_count,max_retry,lease_owner,lease_until,heartbeat_at,started_at)
                VALUES (?,?,UNHEX(SHA2(?,256)),'KNOWLEDGE_INDEX',?,'VERIFY','RUNNING',0,3,'old-owner',?,?,?)
                """,job,"LEASE-"+job,"lease-job-"+job,version,NOW,NOW.minusSeconds(30),NOW.minusSeconds(60));
    }
    @AfterEach void cleanup(){
        jdbc.update("DELETE FROM ai_knowledge_chunk WHERE knowledge_version_id=?",version);
        jdbc.update("DELETE FROM ops_index_job WHERE id=?",job);
        jdbc.update("DELETE FROM ai_knowledge_version WHERE id=?",version);
    }
    List<KnowledgeIndexJobClaim> claim(String owner,LocalDateTime now){return tx.execute(s->jobs.claimBatch(owner,1,now,now.plusSeconds(60)));}
    KnowledgeIndexJobCompletionService completion(LocalDateTime now){return new KnowledgeIndexJobCompletionService(results,new JdbcKnowledgeChunkWriteRepository(jdbc),Clock.fixed(now.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));}

    @Test void expiredReclaimConsumesBudgetAndFencesOldOwnerBeforeNewOwnerCompletes(){
        var current=claim("new-owner",NOW).getFirst();assertThat(current.id()).isEqualTo(job);assertThat(current.retryCount()).isEqualTo(1);
        assertThat(current.stage()).isEqualTo(KnowledgeIndexStage.VERIFY);assertThat(current.leaseUntil()).isEqualTo(NOW.plusSeconds(60));
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(1);
        assertThat(jobs.heartbeat(job,"old-owner",NOW,NOW.plusSeconds(90))).isFalse();
        assertThat(jobs.advanceStage(job,"old-owner",KnowledgeIndexStage.VERIFY,KnowledgeIndexStage.SWITCH_ALIAS,95,NOW)).isFalse();
        assertThat(results.fail(job,version,"old-owner","OLD_WORKER","safe",NOW)).isFalse();
        var old=new KnowledgeIndexJobClaim(job,current.jobNo(),version,current.stage(),0,NOW);
        var chunks=List.of(new KnowledgeIndexedChunk(1,1,1,10,"b".repeat(64),version+":1"));
        assertThatThrownBy(()->tx.executeWithoutResult(s->completion(NOW).registerVerified(old,"old-owner",SOURCE,chunks))).isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isZero();
        assertThat(jobs.heartbeat(job,"new-owner",NOW,NOW.plusSeconds(60))).isTrue();
        tx.executeWithoutResult(s->completion(NOW).registerVerified(current,"new-owner",SOURCE,chunks));
        assertThat(jobs.advanceStage(job,"new-owner",KnowledgeIndexStage.VERIFY,KnowledgeIndexStage.SWITCH_ALIAS,95,NOW)).isTrue();
        assertThat(results.succeed(job,version,"old-owner",1,NOW)).isFalse();
        tx.executeWithoutResult(s->completion(NOW).succeed(current,"new-owner",1));
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("SUCCEEDED");
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("INDEXING");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isEqualTo(1);
    }

    @Test void repeatedExpiryExhaustsSharedBudgetWithoutAnotherClaim(){
        for(int retry=1;retry<=3;retry++){
            LocalDateTime at=NOW.plusSeconds(60L*(retry-1));var c=claim("replacement-"+retry,at);
            assertThat(c).singleElement().satisfies(x->assertThat(x.retryCount()).isEqualTo(retryCount(at)));
            assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(retry);
            assertThat(claim("early",at.plusSeconds(59))).isEmpty();
        }
        var terminalAt=NOW.plusSeconds(180);assertThat(claim("fourth-replacement",terminalAt)).isEmpty();assertTerminal(terminalAt);
        assertThat(jobs.scheduleRetry(job,3,terminalAt.plusSeconds(30))).isFalse();
        assertThat(jobs.heartbeat(job,"replacement-3",terminalAt,terminalAt.plusSeconds(60))).isFalse();
        assertThat(results.fail(job,version,"replacement-3","OLD_WORKER","safe",terminalAt)).isFalse();
        assertThat(claim("much-later",terminalAt.plusDays(1))).isEmpty();assertTerminal(terminalAt);
    }
    static int retryCount(LocalDateTime at){return (int)(Duration.between(NOW,at).toSeconds()/60)+1;}

    @Test void pendingAndDueRetryKeepTheirAlreadyAssignedCounts(){
        jdbc.update("UPDATE ops_index_job SET status='PENDING',retry_count=2,lease_owner=NULL,lease_until=NULL WHERE id=?",job);
        assertThat(claim("pending-owner",NOW)).singleElement().satisfies(c->assertThat(c.retryCount()).isEqualTo(2));
        jdbc.update("UPDATE ops_index_job SET status='RETRY_WAIT',retry_count=3,lease_owner=NULL,lease_until=NULL,next_retry_at=? WHERE id=?",NOW.plusSeconds(30),job);
        jdbc.update("UPDATE ai_knowledge_version SET status='FAILED' WHERE id=?",version);
        assertThat(claim("too-early",NOW)).isEmpty();
        assertThat(claim("last-attempt",NOW.plusSeconds(30))).singleElement().satisfies(c->assertThat(c.retryCount()).isEqualTo(3));
        assertThat(jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isNull();
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("INDEXING");
    }

    @Test void dependencyFailureAndLeaseExpiryConsumeTheSameBudget(){
        jdbc.update("UPDATE ops_index_job SET lease_until=? WHERE id=?",NOW.plusSeconds(60),job);
        var original=new KnowledgeIndexJobClaim(job,"LEASE-"+job,version,KnowledgeIndexStage.VERIFY,0,NOW.plusSeconds(60));
        assertThat(tx.<Boolean>execute(s->completion(NOW).retryAfterDependencyFailure(original,"old-owner","EMBEDDING_UNAVAILABLE"))).isTrue();
        var firstDue=jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);
        assertThat(firstDue).isEqualTo(NOW.plusSeconds(30));
        var dependencyRetry=claim("dependency-retry",firstDue).getFirst();assertThat(dependencyRetry.retryCount()).isEqualTo(1);
        var expiredAt=dependencyRetry.leaseUntil();var reclaimed=claim("expiry-retry",expiredAt).getFirst();assertThat(reclaimed.retryCount()).isEqualTo(2);
        assertThat(tx.<Boolean>execute(s->completion(expiredAt).retryAfterDependencyFailure(reclaimed,"expiry-retry","EMBEDDING_UNAVAILABLE"))).isTrue();
        var finalDue=jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);
        assertThat(finalDue).isEqualTo(expiredAt.plusSeconds(120));
        var last=claim("final-budget-attempt",finalDue).getFirst();assertThat(last.retryCount()).isEqualTo(3);
        assertThat(claim("no-extra-budget",last.leaseUntil())).isEmpty();assertTerminal(last.leaseUntil());
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(3);
    }

    @Test void missingLeaseAtZeroBudgetTerminatesAndSourceDisableStillBlocksClaim(){
        jdbc.update("UPDATE ops_index_job SET max_retry=0,lease_until=NULL WHERE id=?",job);
        jdbc.update("UPDATE ai_knowledge_source SET status='DISABLED' WHERE id=?",SOURCE);
        try{assertThat(claim("disabled-source",NOW)).isEmpty();assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("RUNNING");}
        finally{jdbc.update("UPDATE ai_knowledge_source SET status='ENABLED' WHERE id=?",SOURCE);}
        assertThat(claim("no-budget",NOW)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isZero();assertTerminal(NOW);
    }

    @Test void versionFailureWriteRejectionRollsBackTerminalJobAndCanRecover(){
        jdbc.update("UPDATE ops_index_job SET retry_count=3 WHERE id=?",job);
        jdbc.execute("CREATE TRIGGER reject_lease_terminal BEFORE UPDATE ON ai_knowledge_version FOR EACH ROW BEGIN IF NEW.id="+version+" AND NEW.status='FAILED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic lease terminal rejection'; END IF; END");
        try{
            assertThatThrownBy(()->claim("terminal-writer",NOW)).isInstanceOf(RuntimeException.class);
            assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("RUNNING");
            assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("old-owner");
            assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isNull();
            assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("INDEXING");
        }finally{jdbc.execute("DROP TRIGGER reject_lease_terminal");}
        assertThat(claim("recovered-terminal-writer",NOW)).isEmpty();assertTerminal(NOW);
    }

    @Test void concurrentReclaimSkipsLockedJobAndConsumesBudgetOnce()throws Exception{
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var executor=Executors.newSingleThreadExecutor();
        try{
            var first=executor.submit(()->tx.execute(s->{var c=jobs.claimBatch("first-owner",1,NOW,NOW.plusSeconds(60));entered.countDown();try{if(!release.await(10,TimeUnit.SECONDS))throw new IllegalStateException("synthetic release timeout");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}return c;}));
            try{assertThat(entered.await(5,TimeUnit.SECONDS)).isTrue();assertThat(claim("second-owner",NOW)).isEmpty();}finally{release.countDown();}
            assertThat(first.get(5,TimeUnit.SECONDS)).singleElement().satisfies(c->assertThat(c.retryCount()).isEqualTo(1));
            assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("first-owner");
            assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(1);
        }finally{release.countDown();executor.shutdownNow();}
    }
    void assertTerminal(LocalDateTime at){
        var row=jdbc.queryForMap("SELECT status,error_code,error_message,lease_owner,lease_until,heartbeat_at,next_retry_at,finished_at FROM ops_index_job WHERE id=?",job);
        assertThat(row).containsEntry("status","FAILED").containsEntry("error_code","KNOWLEDGE_LEASE_EXPIRED").containsEntry("lease_owner",null).containsEntry("lease_until",null).containsEntry("heartbeat_at",null).containsEntry("next_retry_at",null);
        assertThat(row.get("error_message")).isEqualTo("Knowledge index worker lease expired and the retry budget is exhausted.");
        assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isEqualTo(at);
        assertThat(jdbc.queryForMap("SELECT status,error_code FROM ai_knowledge_version WHERE id=?",version)).containsEntry("status","FAILED").containsEntry("error_code","KNOWLEDGE_LEASE_EXPIRED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isZero();
    }
}
