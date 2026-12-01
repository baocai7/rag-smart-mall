// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;

// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 KnowledgeIndexJobCompletionService：在租约保护下登记验证片段、完成索引或安排有预算的依赖故障重试。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobCompletionService;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：知识模块共享测试与业务类型。
import com.example.smartmall.knowledge.infrastructure.*;
// 引入 *：本地临时文件、字符编码及字节处理。
import java.nio.file.*;
// 引入 *：* 提供的类型或方法支持。
import java.sql.*;
// 引入 *：UTC 时间、时长和租约截止时间计算。
import java.time.*;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 Flyway：Flyway 提供的类型或方法支持。
import org.flywaydb.core.Flyway;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.*;
// 引入 FileSystemResource：FileSystemResource 提供的类型或方法支持。
import org.springframework.core.io.FileSystemResource;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 *：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.datasource.*;
// 引入 ScriptUtils：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.datasource.init.ScriptUtils;
// 引入 TransactionTemplate：Spring 事务边界与隔离控制。
import org.springframework.transaction.support.TransactionTemplate;
// 引入 MySQLContainer：隔离数据库或对象存储测试容器。
import org.testcontainers.containers.MySQLContainer;
// 引入 *：隔离数据库或对象存储测试容器。
import org.testcontainers.junit.jupiter.*;

/** Only synthetic rows in a disposable MySQL container; existing project databases are untouched. */
// 由测试框架管理隔离依赖容器。
@Testcontainers
// 验证KnowledgeIndexJobCompletion的正常路径、边界与失败保护。
class KnowledgeIndexJobCompletionIT {
    // 声明当前集成测试使用的隔离容器。
    @Container
    // 建立 MYSQL（MYSQL）：MySQLContainer 数据。
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 为当前测试容器使用独立业务数据库。
            .withDatabaseName("knowledge_completion_it").withUsername("test").withPassword("test");
    // 声明或接收 jdbc：JDBC 数据库访问器。
    static JdbcTemplate jdbc;
    // 声明或接收 results：索引任务结果仓储。
    static JdbcKnowledgeIndexJobResultRepository results;
    // 声明 jobs，承载当前方法或结果结构的对应业务数据。
    static JdbcKnowledgeIndexJobRepository jobs;
    // 声明或接收 completion：索引结果登记与终态服务。
    static KnowledgeIndexJobCompletionService completion;
    // 声明 tx，承载当前方法或结果结构的对应业务数据。
    static TransactionTemplate tx;
    // 计算并保存 PUBLISHER（PUBLISHER）：996001L。
    static final long PUBLISHER=996001L;
    // 声明或接收 versionId：知识版本标识。
    long versionId;
    // 声明或接收 jobId：索引任务标识。
    long jobId;
    // 声明或接收 now：当前 UTC 时间。
    LocalDateTime now;
    // 声明或接收 claim：本 worker 持有的任务领取凭据。
    KnowledgeIndexJobClaim claim;
    // 声明或接收 chunks：ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录查询结果集合。
    List<KnowledgeIndexedChunk> chunks;

    // 本测试类执行前准备共享容器或样本。
    @BeforeAll
    // 准备测试需要的数据库、迁移与业务样本。
    static void prepare() throws Exception {
        // 使用 Flyway 的 configure 处理当前参数，结果用于本段业务约束校验。
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 从项目迁移资源初始化测试库，并禁用清理或变量替换等非预期行为。
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        // 建立 ds（ds）：DriverManagerDataSource 数据。
        var ds = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        // 更新 jdbc（JDBC 数据库访问器）为JdbcTemplate 数据。
        jdbc = new JdbcTemplate(ds);
        // 逐项处理固定样本或只读集合，当前项为 seed（seed）。
        for (String seed : List.of("catalog-demo.sql", "knowledge-demo.sql")) {
            // 计算并保存 path（本地文件路径）：Path.of("deploy/seed", seed)。
            var path = Path.of("deploy/seed", seed);
            // 根据本地文件路径判断是否进入本分支（!Files.exists(path)) path = Path.of("../deploy/seed", seed);）。
            if (!Files.exists(path)) path = Path.of("../deploy/seed", seed);
            // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
            try (Connection connection = ds.getConnection()) {
                // 使用 ScriptUtils 的 executeSqlScript 处理当前参数，结果用于本段业务约束校验。
                ScriptUtils.executeSqlScript(connection, new FileSystemResource(path));
            }
        }
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (996001,'completion_publisher','!synthetic-not-a-login','Synthetic publisher','ACTIVE')");
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 996001,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        // 更新 results（索引任务结果仓储）为JdbcKnowledgeIndexJobResultRepository 数据。
        results = new JdbcKnowledgeIndexJobResultRepository(jdbc);
        // 更新 jobs（jobs）为JdbcKnowledgeIndexJobRepository 数据。
        jobs = new JdbcKnowledgeIndexJobRepository(jdbc);
        // 更新 completion（索引结果登记与终态服务）为KnowledgeIndexJobCompletionService 数据。
        completion = new KnowledgeIndexJobCompletionService(results,
                // 提供当前测试或业务映射需要的具体数据样本：JdbcKnowledgeChunkWriteRepository 数据。
                new JdbcKnowledgeChunkWriteRepository(jdbc), Clock.systemUTC());
        // 更新 tx（tx）为TransactionTemplate 数据。
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
    }

    // 每个测试前建立本场景独立初始状态。
    @BeforeEach
    // 插入测试索引任务及关联知识版本。
    void insertJob() {
        // 更新 versionId（知识版本标识）为新分配的雪花标识。
        versionId = IdWorker.getId();
        // 更新 jobId（索引任务标识）为新分配的雪花标识。
        jobId = IdWorker.getId();
        // 更新 now（当前 UTC 时间）为LocalDateTime中的当前 UTC 时间。
        now = LocalDateTime.now(ZoneOffset.UTC);
        // 按身份和预期状态条件更新 ai_knowledge_version，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbc.update("""
                INSERT INTO ai_knowledge_version
                    (id, source_id, version_no, file_id, content_hash, status)
                VALUES (?, 88041001, ?, 88031001, UNHEX(SHA2(?, 256)), 'INDEXING')
                """, versionId, (int) (versionId % 1_000_000_000), "completion-" + versionId);
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        jdbc.update("""
                INSERT INTO ops_index_job
                    (id, job_no, idempotency_key, job_type, knowledge_version_id, stage,
                     status, lease_owner, lease_until, started_at)
                VALUES (?, ?, UNHEX(SHA2(?, 256)), 'KNOWLEDGE_INDEX', ?, 'VERIFY',
                        'RUNNING', 'owner', ?, ?)
                """, jobId, "KB" + jobId, "job-" + jobId, versionId, now.plusMinutes(2), now);
        // 更新 claim（本 worker 持有的任务领取凭据）为一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
        claim = new KnowledgeIndexJobClaim(jobId, "KB" + jobId, versionId, KnowledgeIndexStage.VERIFY, 0,
                // 使用 当前 UTC 时间 的 plusMinutes 处理当前参数，结果用于本段业务约束校验。
                now.plusMinutes(2));
        // 更新 chunks（ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录查询结果集合）为固定样本或只读集合。
        chunks = List.of(new KnowledgeIndexedChunk(1, 1, 1, 10, "a".repeat(64), versionId + ":1"));
    }

    // 标记独立业务场景测试。
    @Test
    // 验证索引验证成功可结束任务，但不会自动把知识版本发布为 ACTIVE。
    void verifiedJobFinishesWithoutAutomaticallyPublishingVersion() {
        // 使用 tx 的 executeWithoutResult 处理当前参数，结果用于本段业务约束校验。
        tx.executeWithoutResult(status -> completion.registerVerified(claim, "owner", 88041001L, chunks));
        // 检查验证索引版本有效后，在租约保护下提交索引任务成功终态，下方断言限定预期状态或数据。
        assertThat(results.succeed(jobId, versionId, "owner", 1, now)).isFalse();
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET stage = 'SWITCH_ALIAS' WHERE id = ?", jobId);
        // 使用 tx 的 executeWithoutResult 处理当前参数，结果用于本段业务约束校验。
        tx.executeWithoutResult(status -> completion.succeed(claim, "owner", 1));
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?", String.class, jobId))
                // 断言实际值精确等于 "SUCCEEDED"。
                .isEqualTo("SUCCEEDED");
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForMap("SELECT stage, progress_percent, target_version, lease_owner FROM ops_index_job WHERE id = ?", jobId))
                // 逐项核对持久化状态、租约和重试字段与本场景期望一致（.containsEntry("stage", "DONE").containsEntry("lease_owner", null)）。
                .containsEntry("stage", "DONE").containsEntry("lease_owner", null);
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT target_version FROM ops_index_job WHERE id = ?", Long.class, jobId))
                // 断言实际值精确等于 1L。
                .isEqualTo(1L);
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, versionId))
                // 断言实际值精确等于 "INDEXING"。
                .isEqualTo("INDEXING");
    }

    // 标记独立业务场景测试。
    @Test
    // 验证租约过期且任务重新分配后，旧持有者不得登记片段或改变终态。
    void expiredAndReassignedOwnerCannotRegisterChunksOrChangeTerminalState() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET lease_owner = 'new-owner' WHERE id = ?", jobId);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> tx.executeWithoutResult(status ->
                // 锁定当前 worker 的验证阶段，再登记已核实的片段来源数据。
                completion.registerVerified(claim, "owner", 88041001L, chunks))).isInstanceOf(RuntimeException.class);
        // 检查在当前状态和租约约束下登记处理失败，下方断言限定预期状态或数据。
        assertThat(results.fail(jobId, versionId, "owner", "FAILED", "safe", now)).isFalse();
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id = ?",
                // 声明或接收 versionId：知识版本标识。
                Integer.class, versionId)).isZero();
        // 检查参数化 SQL 查询所得业务记录；要求精确等于 "RUNNING"。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?", String.class, jobId)).isEqualTo("RUNNING");
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 expiredLeaseCannotCompleteEvenWithRegisteredChunks：租约领取、失效与旧持有者隔离符合约定。
    void expiredLeaseCannotCompleteEvenWithRegisteredChunks() {
        // 使用 tx 的 executeWithoutResult 处理当前参数，结果用于本段业务约束校验。
        tx.executeWithoutResult(status -> completion.registerVerified(claim, "owner", 88041001L, chunks));
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET stage = 'SWITCH_ALIAS', lease_until = ? WHERE id = ?",
                // 使用 当前 UTC 时间 的 minusSeconds 处理当前参数，结果用于本段业务约束校验。
                now.minusSeconds(1), jobId);
        // 检查验证索引版本有效后，在租约保护下提交索引任务成功终态，下方断言限定预期状态或数据。
        assertThat(results.succeed(jobId, versionId, "owner", 1, now)).isFalse();
        // 检查在当前状态和租约约束下登记处理失败，下方断言限定预期状态或数据。
        assertThat(results.fail(jobId, versionId, "owner", "FAILED", "safe", now)).isFalse();
    }

    // 标记独立业务场景测试。
    @Test
    // 验证向量化阶段失败重试重新进入处理中状态，避免版本残留失败态。
    void failedEmbeddingStageCanBeRetriedWithoutLeavingVersionFailed() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET stage = 'EMBED' WHERE id = ?", jobId);
        // 检查在当前状态和租约约束下登记处理失败，下方断言限定预期状态或数据。
        assertThat(results.fail(jobId, versionId, "owner", "MODEL_QUOTA_EXHAUSTED", "safe", now)).isTrue();
        // 检查仅在预期计数和可重试状态匹配时安排下次执行，下方断言限定预期状态或数据。
        assertThat(jobs.scheduleRetry(jobId, 0, now.minusSeconds(1))).isTrue();
        // Other test rows are made ineligible so the assertion checks this specific retry.
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET lease_until = ? WHERE id <> ? AND status = 'RUNNING'",
                // 使用 当前 UTC 时间 的 plusHours 处理当前参数，结果用于本段业务约束校验。
                now.plusHours(1), jobId);
        // 计算并保存 claimed（claimed）：串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        var claimed = tx.execute(status -> jobs.claimBatch("retry-owner", 100, now, now.plusMinutes(1)));
        // 检查claimed，下方断言限定预期状态或数据。
        assertThat(claimed).anySatisfy(retry -> {
            // 检查retry的记录标识；要求精确等于 索引任务标识。
            assertThat(retry.id()).isEqualTo(jobId);
            // 检查retry的索引流水线阶段；要求精确等于 KnowledgeIndexStage.EMBED。
            assertThat(retry.stage()).isEqualTo(KnowledgeIndexStage.EMBED);
            // 检查retry的已消耗的重试次数；要求精确等于 1。
            assertThat(retry.retryCount()).isEqualTo(1);
        }
        );
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, versionId))
                // 断言实际值精确等于 "INDEXING"。
                .isEqualTo("INDEXING");
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 dependencyFailureWaitsBeforeRetryAndCanBeClaimedWhenDue：故障保持明确错误与可恢复状态。
    void dependencyFailureWaitsBeforeRetryAndCanBeClaimedWhenDue() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET stage = 'PARSE' WHERE id = ?", jobId);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_version SET status = 'PARSING' WHERE id = ?", versionId);
        // 检查按共享预算安排依赖故障退避重试，预算用尽则进入失败终态，下方断言限定预期状态或数据。
        assertThat(tx.<Boolean>execute(status -> completion.retryAfterDependencyFailure(
                // 传入当前领取凭据、worker 标识和稳定故障码，随后断言状态写入是否被租约与预算允许。
                claim, "owner", "KNOWLEDGE_DEPENDENCY_UNAVAILABLE"))).isTrue();
        // 从 ops_index_job 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        assertThat(jdbc.queryForMap("""
                SELECT status, retry_count, lease_owner, finished_at, error_code
                FROM ops_index_job WHERE id = ?
                """, jobId)).containsEntry("status", "RETRY_WAIT")
                // 逐项核对持久化状态、租约和重试字段与本场景期望一致（.containsEntry("retry_count", 1).containsEntry("lease_owner", null)）。
                .containsEntry("retry_count", 1).containsEntry("lease_owner", null)
                // 逐项核对持久化状态、租约和重试字段与本场景期望一致（.containsEntry("finished_at", null).containsEntry("error_code", "KNOWLEDGE_DEPENDENCY_UNAVAILABLE")）。
                .containsEntry("finished_at", null).containsEntry("error_code", "KNOWLEDGE_DEPENDENCY_UNAVAILABLE");
        // 计算并保存 due（due）：参数化 SQL 查询所得业务记录。
        LocalDateTime due = jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id = ?",
                // 声明或接收 jobId：索引任务标识。
                LocalDateTime.class, jobId);
        // 检查due，下方断言限定预期状态或数据。
        assertThat(due).isAfter(now.plusSeconds(25)).isBefore(now.plusSeconds(40));
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id = ?",
                // 声明或接收 versionId：知识版本标识。
                String.class, versionId)).isEqualTo("FAILED");
        // 计算并保存 early（early）：串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        var early = tx.execute(status -> jobs.claimBatch("retry-owner", 100, now, now.plusMinutes(1)));
        // 检查early，下方断言限定预期状态或数据。
        assertThat(early).noneMatch(retry -> retry.id() == jobId);
        // 计算并保存 ready（ready）：串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        var ready = tx.execute(status -> jobs.claimBatch("retry-owner", 100, due.plusSeconds(1), due.plusMinutes(1)));
        // 检查ready，下方断言限定预期状态或数据。
        assertThat(ready).anySatisfy(retry -> {
            // 检查retry的记录标识；要求精确等于 索引任务标识。
            assertThat(retry.id()).isEqualTo(jobId);
            // 检查retry的索引流水线阶段；要求精确等于 KnowledgeIndexStage.PARSE。
            assertThat(retry.stage()).isEqualTo(KnowledgeIndexStage.PARSE);
            // 检查retry的已消耗的重试次数；要求精确等于 1。
            assertThat(retry.retryCount()).isEqualTo(1);
        }
        );
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 exhaustedDependencyRetryBudgetBecomesTerminalWithoutIncreasingCount：失败重试和对象删除次数不能超过持久化预算。
    void exhaustedDependencyRetryBudgetBecomesTerminalWithoutIncreasingCount() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET retry_count = max_retry WHERE id = ?", jobId);
        // 计算并保存 exhausted（exhausted）：参数化 SQL 查询所得业务记录。
        int exhausted = jdbc.queryForObject("SELECT max_retry FROM ops_index_job WHERE id = ?", Integer.class, jobId);
        // 建立 exhaustedClaim（exhaustedClaim）：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
        var exhaustedClaim = new KnowledgeIndexJobClaim(jobId, claim.jobNo(), versionId, claim.stage(),
                // 传入本 worker 持有的任务领取凭据的租约失效时间，供当前对象映射或边界校验使用。
                exhausted, claim.leaseUntil());
        // 检查按共享预算安排依赖故障退避重试，预算用尽则进入失败终态，下方断言限定预期状态或数据。
        assertThat(tx.<Boolean>execute(status -> completion.retryAfterDependencyFailure(
                // 传入当前领取凭据、worker 标识和稳定故障码，随后断言状态写入是否被租约与预算允许。
                exhaustedClaim, "owner", "EMBEDDING_UNAVAILABLE"))).isTrue();
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForMap("SELECT status, retry_count, next_retry_at, lease_owner FROM ops_index_job WHERE id = ?", jobId))
                // 逐项核对持久化状态、租约和重试字段与本场景期望一致（.containsEntry("status", "FAILED").containsEntry("retry_count", exhausted)）。
                .containsEntry("status", "FAILED").containsEntry("retry_count", exhausted)
                // 逐项核对持久化状态、租约和重试字段与本场景期望一致（.containsEntry("next_retry_at", null).containsEntry("lease_owner", null)）。
                .containsEntry("next_retry_at", null).containsEntry("lease_owner", null);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 expiredOrReassignedLeaseCannotScheduleDependencyRetry：租约领取、失效与旧持有者隔离符合约定。
    void expiredOrReassignedLeaseCannotScheduleDependencyRetry() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET lease_until = ? WHERE id = ?", now.minusSeconds(1), jobId);
        // 检查按共享预算安排依赖故障退避重试，预算用尽则进入失败终态，下方断言限定预期状态或数据。
        assertThat(tx.<Boolean>execute(status -> completion.retryAfterDependencyFailure(
                // 传入当前领取凭据、worker 标识和稳定故障码，随后断言状态写入是否被租约与预算允许。
                claim, "owner", "EMBEDDING_UNAVAILABLE"))).isFalse();
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET lease_owner = 'new-owner', lease_until = ? WHERE id = ?",
                // 使用 当前 UTC 时间 的 plusMinutes 处理当前参数，结果用于本段业务约束校验。
                now.plusMinutes(1), jobId);
        // 检查按共享预算安排依赖故障退避重试，预算用尽则进入失败终态，下方断言限定预期状态或数据。
        assertThat(tx.<Boolean>execute(status -> completion.retryAfterDependencyFailure(
                // 传入当前领取凭据、worker 标识和稳定故障码，随后断言状态写入是否被租约与预算允许。
                claim, "owner", "EMBEDDING_UNAVAILABLE"))).isFalse();
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForMap("SELECT status, retry_count, lease_owner FROM ops_index_job WHERE id = ?", jobId))
                // 逐项核对持久化状态、租约和重试字段与本场景期望一致（.containsEntry("status", "RUNNING").containsEntry("retry_count", 0)）。
                .containsEntry("status", "RUNNING").containsEntry("retry_count", 0)
                // 逐项核对持久化状态、租约和重试字段与本场景期望一致（.containsEntry("lease_owner", "new-owner")）。
                .containsEntry("lease_owner", "new-owner");
    }

    // 标记独立业务场景测试。
    @Test
    // 验证片段登记数与验证快照不一致时禁止提交索引成功。
    void mismatchedChunkCountPreventsSuccessfulCompletion() {
        // 使用 tx 的 executeWithoutResult 处理当前参数，结果用于本段业务约束校验。
        tx.executeWithoutResult(status -> completion.registerVerified(claim, "owner", 88041001L, chunks));
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_version SET chunk_count = 2 WHERE id = ?", versionId);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET stage = 'SWITCH_ALIAS' WHERE id = ?", jobId);
        // 检查验证索引版本有效后，在租约保护下提交索引任务成功终态，下方断言限定预期状态或数据。
        assertThat(results.succeed(jobId, versionId, "owner", 1, now)).isFalse();
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 publicationDisableAndRollbackAreAtomicAndAudited：事务失败时不留下部分完成的状态。
    void publicationDisableAndRollbackAreAtomicAndAudited() {
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        readyForPublication();
        // 建立 lifecycle（文件状态迁移服务）：JdbcKnowledgeVersionLifecycleRepository 数据。
        var lifecycle = new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        // 计算并保存 snapshot（snapshot）：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        var snapshot = lifecycle.findPublication(versionId).orElseThrow();
        // 计算并保存 expected（预期校验值）：snapshot的知识源乐观锁版本。
        int expected = snapshot.sourceVersion();
        // 计算并保存 published（published）：串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        var published = tx.execute(status -> lifecycle.activate(snapshot, expected, PUBLISHER,
                // 传入snapshot的知识源乐观锁版本，供当前对象映射或边界校验使用。
                "01K80000000000000000000031", false, now, consent(versionId,snapshot.sourceVersion(),"PUBLISH")));
        // 检查published的业务状态；要求精确等于 "ACTIVE"。
        assertThat(published.status()).isEqualTo("ACTIVE");
        // 检查将标识转换为十进制文本；要求精确等于 "PRODUCT_OPERATOR"。
        assertThat(jdbc.queryForObject("SELECT actor_role_code FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION' AND target_id=?",String.class,Long.toString(versionId))).isEqualTo("PRODUCT_OPERATOR");
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id = 88041001 AND status = 'ACTIVE'", Integer.class))
                // 断言实际值精确等于 1。
                .isEqualTo(1);
        // 计算并保存 disabled（disabled）：串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        var disabled = tx.execute(status -> lifecycle.disable(versionId, expected + 1, PUBLISHER,
                // 为当前构造或调用提供当前 UTC 时间、用户对目标、操作及源版本的明确确认、知识版本标识、预期校验值。
                "01K80000000000000000000031", now, consent(versionId,expected+1,"DISABLE")));
        // 检查disabled的业务状态；要求精确等于 "DISABLED"。
        assertThat(disabled.status()).isEqualTo("DISABLED");
        // 检查JdbcKnowledgeRetrievalScopeRepository 数据，下方断言限定预期状态或数据。
        assertThat(new JdbcKnowledgeRetrievalScopeRepository(jdbc).findVerifiedActiveVersionIds("88041001", null, 100)).isEmpty();
        // 计算并保存 rollback（是否执行回滚发布）：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        var rollback = lifecycle.findPublication(versionId).orElseThrow();
        // 使用 tx 的 executeWithoutResult 处理当前参数，结果用于本段业务约束校验。
        tx.executeWithoutResult(status -> lifecycle.activate(rollback, expected + 2, PUBLISHER,
                // 为当前构造或调用提供当前 UTC 时间、用户对目标、操作及源版本的明确确认、知识版本标识、预期校验值。
                "01K80000000000000000000031", true, now, consent(versionId,expected+2,"ROLLBACK")));
        // 检查JdbcKnowledgeRetrievalScopeRepository 数据，下方断言限定预期状态或数据。
        assertThat(new JdbcKnowledgeRetrievalScopeRepository(jdbc).findVerifiedActiveVersionIds("88041001", null, 100))
                // 断言集合按顺序只包含 将标识转换为十进制文本。
                .containsExactly(Long.toString(versionId));
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type = 'AI_KNOWLEDGE_VERSION' AND target_id = ?",
                // 使用 Long 的 toString 处理当前参数，结果用于本段业务约束校验。
                Integer.class, Long.toString(versionId))).isEqualTo(3);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 auditFailureRollsBackActivationAndSourceVersion：审计失败不能被包装为业务成功。
    void auditFailureRollsBackActivationAndSourceVersion() {
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        readyForPublication();
        // 建立 lifecycle（文件状态迁移服务）：JdbcKnowledgeVersionLifecycleRepository 数据。
        var lifecycle = new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        // 计算并保存 snapshot（snapshot）：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        var snapshot = lifecycle.findPublication(versionId).orElseThrow();
        // 计算并保存 activeBefore（activeBefore）：参数化 SQL 查询所得业务记录。
        var activeBefore = jdbc.queryForList("SELECT id FROM ai_knowledge_version WHERE source_id = 88041001 AND status = 'ACTIVE'", Long.class);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> lifecycle.activate(snapshot, snapshot.sourceVersion(),
                // 传入snapshot的知识源乐观锁版本，供当前对象映射或边界校验使用。
                PUBLISHER, "x".repeat(200), false, now, consent(versionId,snapshot.sourceVersion(),"PUBLISH"))))
                // 断言异常或对象类型为 RuntimeException.class。
                .isInstanceOf(RuntimeException.class);
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForList("SELECT id FROM ai_knowledge_version WHERE source_id = 88041001 AND status = 'ACTIVE'", Long.class))
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .containsExactlyElementsOf(activeBefore);
        // 检查读取发布所需的版本、知识源乐观锁及已登记片段快照；要求精确等于 snapshot。
        assertThat(lifecycle.findPublication(versionId).orElseThrow()).isEqualTo(snapshot);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证陈旧发布快照不能替换知识源较新的状态。
    void stalePublicationCannotReplaceNewerSourceState() {
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        readyForPublication();
        // 建立 lifecycle（文件状态迁移服务）：JdbcKnowledgeVersionLifecycleRepository 数据。
        var lifecycle = new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        // 计算并保存 snapshot（snapshot）：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        var snapshot = lifecycle.findPublication(versionId).orElseThrow();
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_source SET version = version + 1 WHERE id = 88041001");
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> lifecycle.activate(snapshot, snapshot.sourceVersion(),
                // 传入snapshot的知识源乐观锁版本，供当前对象映射或边界校验使用。
                PUBLISHER, "01K80000000000000000000031", false, now, consent(versionId,snapshot.sourceVersion(),"PUBLISH")))).isInstanceOf(RuntimeException.class);
        // 检查参数化 SQL 查询所得业务记录；要求精确等于 "INDEXING"。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, versionId)).isEqualTo("INDEXING");
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 directLifecycleWriteCannotBypassCurrentPublisherAuthority：当前有效授权必须优先于旧身份快照。
    void directLifecycleWriteCannotBypassCurrentPublisherAuthority() {
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        readyForPublication();
        // 建立 lifecycle（文件状态迁移服务）：JdbcKnowledgeVersionLifecycleRepository 数据。
        var lifecycle=new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        // 计算并保存 snapshot（snapshot）：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        var snapshot=lifecycle.findPublication(versionId).orElseThrow();
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> lifecycle.activate(snapshot,snapshot.sourceVersion(),
                // 传入snapshot的知识源乐观锁版本，供当前对象映射或边界校验使用。
                88000001L,"01K80000000000000000000031",false,now,consent(versionId,snapshot.sourceVersion(),"PUBLISH"))))
                // 断言异常或对象类型为 com.example.smartmall.shared.error.ApiException.class（稳定失败分类）。
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class)
                // 对返回对象执行更细的业务断言 本次业务参数的组合结果。
                .satisfies(e -> assertThat(((com.example.smartmall.shared.error.ApiException)e).errorCode()).isEqualTo(com.example.smartmall.shared.error.ErrorCode.ACCESS_DENIED));
        // 检查读取发布所需的版本、知识源乐观锁及已登记片段快照；要求精确等于 snapshot。
        assertThat(lifecycle.findPublication(versionId).orElseThrow()).isEqualTo(snapshot);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 authorityRevokedAfterSnapshotBlocksDirectTransaction：当前有效授权必须优先于旧身份快照。
    void authorityRevokedAfterSnapshotBlocksDirectTransaction() {
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        readyForPublication();
        // 建立 lifecycle（文件状态迁移服务）：JdbcKnowledgeVersionLifecycleRepository 数据。
        var lifecycle=new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        // 计算并保存 snapshot（snapshot）：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        var snapshot=lifecycle.findPublication(versionId).orElseThrow();
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=?",PUBLISHER);
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
            assertThatThrownBy(() -> tx.executeWithoutResult(status -> lifecycle.activate(snapshot,snapshot.sourceVersion(),
                    // 传入snapshot的知识源乐观锁版本，供当前对象映射或边界校验使用。
                    PUBLISHER,"01K80000000000000000000031",false,now,consent(versionId,snapshot.sourceVersion(),"PUBLISH"))))
                    // 断言异常或对象类型为 com.example.smartmall.shared.error.ApiException.class（稳定失败分类）。
                    .isInstanceOf(com.example.smartmall.shared.error.ApiException.class);
            // 检查读取发布所需的版本、知识源乐观锁及已登记片段快照；要求精确等于 snapshot。
            assertThat(lifecycle.findPublication(versionId).orElseThrow()).isEqualTo(snapshot);
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally {
            // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
            jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=?",PUBLISHER);
        }
    }

    // 标记独立业务场景测试。
    @Test
    // 验证直接调用生命周期仓储也不能绕过缺失或不匹配的明确确认。
    void directLifecycleCannotApplyMissingOrMismatchedExplicitConsent() {
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        readyForPublication();
        // 建立 lifecycle（文件状态迁移服务）：JdbcKnowledgeVersionLifecycleRepository 数据。
        var lifecycle=new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        // 计算并保存 snapshot（snapshot）：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        var snapshot=lifecycle.findPublication(versionId).orElseThrow();
        // 计算并保存 consents（consents）：java.util.Arrays.asList(null,consent(versionId+1,snapshot.sourceVersion(),"PUBLISH")（用户对目标、操作及源版本的明确确认、知识版本标识、知识源乐观锁版本）。
        var consents=java.util.Arrays.asList(null,consent(versionId+1,snapshot.sourceVersion(),"PUBLISH"),
                // 传入snapshot的知识源乐观锁版本，供当前对象映射或边界校验使用。
                consent(versionId,snapshot.sourceVersion()+1,"PUBLISH"),consent(versionId,snapshot.sourceVersion(),"ROLLBACK"));
        // 计算并保存 before（操作前快照）：参数化 SQL 查询所得业务记录。
        int before=jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION'",Integer.class);
        // 逐项处理本次业务参数的组合结果，当前项为 confirmation（绑定操作和目标的确认文本）。
        for(var confirmation:consents)assertThatThrownBy(()->tx.executeWithoutResult(status->lifecycle.activate(snapshot,snapshot.sourceVersion(),PUBLISHER,"01K80000000000000000000031",false,now,confirmation)))
                // 断言异常或对象类型为 本次业务参数的组合结果。
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class).satisfies(e->assertThat(((com.example.smartmall.shared.error.ApiException)e).errorCode()).isEqualTo(com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->tx.executeWithoutResult(status->lifecycle.disable(versionId,snapshot.sourceVersion(),PUBLISHER,"01K80000000000000000000031",now,null)))
                // 断言异常或对象类型为 com.example.smartmall.shared.error.ApiException.class（稳定失败分类）。
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class);
        // 检查读取发布所需的版本、知识源乐观锁及已登记片段快照；要求精确等于 snapshot。
        assertThat(lifecycle.findPublication(versionId).orElseThrow()).isEqualTo(snapshot);
        // 检查参数化 SQL 查询所得业务记录；要求精确等于 操作前快照。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION'",Integer.class)).isEqualTo(before);
    }

    // 生成与本场景版本、源乐观锁和操作匹配的明确确认样本。
    private com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent consent(long id,int sourceVersion,String action){
        // 计算并保存 op（op）：com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation.valueOf(action)（业务或审计操作）。
        var op=com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation.valueOf(action);
        // 返回KnowledgeVersionActionConsent 数据。
        return new com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent(id,sourceVersion,op,op.text(id,sourceVersion),op==com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation.ROLLBACK?"Synthetic verified rollback":null);
    }
    // 准备已索引且可验证的发布候选与片段快照。
    private void readyForPublication() {
        // 使用 tx 的 executeWithoutResult 处理当前参数，结果用于本段业务约束校验。
        tx.executeWithoutResult(status -> completion.registerVerified(claim, "owner", 88041001L, chunks));
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET stage = 'SWITCH_ALIAS' WHERE id = ?", jobId);
        // 使用 tx 的 executeWithoutResult 处理当前参数，结果用于本段业务约束校验。
        tx.executeWithoutResult(status -> completion.succeed(claim, "owner", 1));
    }

    // 标记独立业务场景测试。
    @Test
    // 验证停用源会隔离运行中任务，阻止迟到 worker 继续登记片段。
    void disablingSourceFencesRunningJobsAndPreventsLateChunkRegistration() {
        // 建立 sources（知识源查询结果）：JdbcKnowledgeSourceRepository 数据。
        var sources = new JdbcKnowledgeSourceRepository(jdbc);
        // 计算并保存 expected（预期校验值）：参数化 SQL 查询所得业务记录。
        int expected = jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id = 88041001", Integer.class);
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 使用 tx 的 executeWithoutResult 处理当前参数，结果用于本段业务约束校验。
            tx.executeWithoutResult(status -> {
                // 检查按乐观锁启停知识源，停用时同时阻止未完成索引任务继续，下方断言限定预期状态或数据。
                assertThat(sources.updateStatus(88041001L, "DISABLED", expected)).isTrue();
                // 停用源时同步终结未完成索引任务并清除租约。
                sources.failUnfinishedIndexJobs(88041001L, now);
            }
            );
            // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
            assertThat(jdbc.queryForMap("SELECT status, error_code, lease_owner FROM ops_index_job WHERE id = ?", jobId))
                    // 逐项核对持久化状态、租约和重试字段与本场景期望一致（.containsEntry("status", "FAILED").containsEntry("error_code", "KNOWLEDGE_SOURCE_DISABLED")）。
                    .containsEntry("status", "FAILED").containsEntry("error_code", "KNOWLEDGE_SOURCE_DISABLED")
                    // 逐项核对持久化状态、租约和重试字段与本场景期望一致（.containsEntry("lease_owner", null)）。
                    .containsEntry("lease_owner", null);
            // 检查jobs中的周期续租任务，下方断言限定预期状态或数据。
            assertThat(jobs.heartbeat(jobId, "owner", now, now.plusMinutes(1))).isFalse();
            // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
            assertThatThrownBy(() -> tx.executeWithoutResult(status ->
                    // 锁定当前 worker 的验证阶段，再登记已核实的片段来源数据。
                    completion.registerVerified(claim, "owner", 88041001L, chunks))).isInstanceOf(RuntimeException.class);
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally {
            // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
            jdbc.update("UPDATE ai_knowledge_source SET status = 'ENABLED', version = version + 1 WHERE id = 88041001");
        }
    }

    // 标记独立业务场景测试。
    @Test
    // 验证并发发布同一源时只有一次激活能提交成功。
    void concurrentPublishRequestsCommitExactlyOneActivation() throws Exception {
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        readyForPublication();
        // 建立 lifecycle（文件状态迁移服务）：JdbcKnowledgeVersionLifecycleRepository 数据。
        var lifecycle = new JdbcKnowledgeVersionLifecycleRepository(jdbc);
        // 计算并保存 snapshot（snapshot）：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        var snapshot = lifecycle.findPublication(versionId).orElseThrow();
        // 建立 start（当前分块起点）：并发测试同步信号。
        var start = new java.util.concurrent.CountDownLatch(1);
        // 计算并保存 pool（pool）：java.util.concurrent.Executors.newFixedThreadPool(2)。
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 publish（publish）：() -> {。
            java.util.concurrent.Callable<Boolean> publish = () -> {
                // 等待测试同步信号，稳定复现并发或撤权时机。
                start.await();
                // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
                try {
                    // 使用 tx 的 executeWithoutResult 处理当前参数，结果用于本段业务约束校验。
                    tx.executeWithoutResult(status -> lifecycle.activate(snapshot, snapshot.sourceVersion(),
                            // 传入snapshot的知识源乐观锁版本，供当前对象映射或边界校验使用。
                            PUBLISHER, "01K80000000000000000000031", false, now, consent(versionId,snapshot.sourceVersion(),"PUBLISH")));
                    // 所有前置检查通过，返回本次条件成立或操作已命中的结果。
                    return true;
                }
                // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
                catch (com.example.smartmall.shared.error.ApiException conflict) {
                    // 检查conflict的稳定业务错误码；要求精确等于 com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT（稳定失败分类）。
                    assertThat(conflict.errorCode()).isEqualTo(com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT);
                    // 返回未命中或不符合条件，调用方不得把该结果当作已成功处理。
                    return false;
                }
            }
            ;
            // 计算并保存 first（第一次处理结果）：pool.submit(publish)。
            var first = pool.submit(publish);
            // 计算并保存 second（第二次处理结果）：pool.submit(publish)。
            var second = pool.submit(publish);
            // 发出测试同步信号，允许另一阶段继续运行。
            start.countDown();
            // 检查固定样本或只读集合，下方断言限定预期状态或数据。
            assertThat(List.of(first.get(10, java.util.concurrent.TimeUnit.SECONDS),
                    // 打开私有对象输入流，调用者负责关闭。
                    second.get(10, java.util.concurrent.TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
            // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id = 88041001 AND status = 'ACTIVE'", Integer.class))
                    // 断言实际值精确等于 1。
                    .isEqualTo(1);
            // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type = 'AI_KNOWLEDGE_VERSION' AND target_id = ?",
                    // 使用 Long 的 toString 处理当前参数，结果用于本段业务约束校验。
                    Integer.class, Long.toString(versionId))).isEqualTo(1);
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally {
            // 使用 pool 的 shutdownNow 处理当前参数，结果用于本段业务约束校验。
            pool.shutdownNow();
        }
    }
}
