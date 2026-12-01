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
// 引入 Connection：Connection 提供的类型或方法支持。
import java.sql.Connection;
// 引入 *：UTC 时间、时长和租约截止时间计算。
import java.time.*;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 *：线程调度、心跳与并发控制。
import java.util.concurrent.*;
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

/** Logical expiry boundaries in disposable MySQL, not a process-kill or wall-clock lease test. */
// 由测试框架管理隔离依赖容器。
@Testcontainers
// 验证KnowledgeLeaseRecovery的正常路径、边界与失败保护。
class KnowledgeLeaseRecoveryIT {
    // 声明当前集成测试使用的隔离容器。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            // 测试只使用现有容器镜像，并为当前场景选择独立数据库。
            .withImagePullPolicy(n->false).withDatabaseName("knowledge_lease_recovery_it")
            // 配置隔离测试数据库使用的样本登录参数。
            .withUsername("test").withPassword("synthetic-test")
            // 指定隔离测试容器启动时需要的服务参数。
            .withCommand("--log-bin-trust-function-creators=1");
    // 声明或接收 jdbc：JDBC 数据库访问器。
    static JdbcTemplate jdbc;
    // 声明 jobs，承载当前方法或结果结构的对应业务数据。
    static JdbcKnowledgeIndexJobRepository jobs;
    // 声明或接收 results：索引任务结果仓储。
    static JdbcKnowledgeIndexJobResultRepository results;
    // 声明 tx，承载当前方法或结果结构的对应业务数据。
    static TransactionTemplate tx;
    // 计算并保存 NOW（NOW）：LocalDateTime.of(2026,10,26,12,0)。
    static final LocalDateTime NOW=LocalDateTime.of(2026,10,26,12,0);
    // 计算并保存 SOURCE（SOURCE）：88041001L。
    static final long SOURCE=88041001L;
    // 声明或接收 version：版本信息。
    long version,job;

    // 准备测试需要的数据库、迁移与业务样本。
    @BeforeAll static void prepare()throws Exception{
        // 使用 Flyway 的 configure 处理当前参数，结果用于本段业务约束校验。
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword())
                // 从项目迁移资源初始化测试库，并禁用清理或变量替换等非预期行为。
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        // 建立 ds（ds）：DriverManagerDataSource 数据。
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());
        // 逐项处理固定样本或只读集合，当前项为 seed（seed）。
        for(String seed:List.of("catalog-demo.sql","knowledge-demo.sql")){
            // 计算并保存 p（p）：Path.of("deploy/seed",seed)。
            Path p=Path.of("deploy/seed",seed);
            // 条件 !Files.exists(p))p=Path.of("../deploy/seed",seed); 决定当前分支。
            if(!Files.exists(p))p=Path.of("../deploy/seed",seed);
            // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
            try(Connection c=ds.getConnection()){
                // 使用 ScriptUtils 的 executeSqlScript 处理当前参数，结果用于本段业务约束校验。
                ScriptUtils.executeSqlScript(c,new FileSystemResource(p));
            }
        }
        // 更新 jdbc（JDBC 数据库访问器）为JdbcTemplate 数据。
        jdbc=new JdbcTemplate(ds);
        // 更新 jobs（jobs）为JdbcKnowledgeIndexJobRepository 数据。
        jobs=new JdbcKnowledgeIndexJobRepository(jdbc);
        // 更新 results（索引任务结果仓储）为JdbcKnowledgeIndexJobResultRepository 数据。
        results=new JdbcKnowledgeIndexJobResultRepository(jdbc);
        // 更新 tx（tx）为TransactionTemplate 数据。
        tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
    }
    // 建立本次场景依赖的文件或版本样本。
    @BeforeEach void fixture(){
        // 更新 version（版本信息）为新分配的雪花标识。
        version=IdWorker.getId();
        // 更新 job（job）为新分配的雪花标识。
        job=IdWorker.getId();
        // 按身份和预期状态条件更新 ai_knowledge_version，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbc.update("""
                INSERT INTO ai_knowledge_version(id,source_id,version_no,file_id,content_hash,status)
                VALUES (?,?,?,88031001,UNHEX(SHA2(?,256)),'INDEXING')
                """,version,SOURCE,(int)(version%1_000_000_000),"lease-version-"+version);
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        jdbc.update("""
                INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,knowledge_version_id,
                    stage,status,retry_count,max_retry,lease_owner,lease_until,heartbeat_at,started_at)
                VALUES (?,?,UNHEX(SHA2(?,256)),'KNOWLEDGE_INDEX',?,'VERIFY','RUNNING',0,3,'old-owner',?,?,?)
                """,job,"LEASE-"+job,"lease-job-"+job,version,NOW,NOW.minusSeconds(30),NOW.minusSeconds(60));
    }
    // 基于确认的文件指纹执行有租约和预算保护的上传清理。
    @AfterEach void cleanup(){
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("DELETE FROM ai_knowledge_chunk WHERE knowledge_version_id=?",version);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("DELETE FROM ops_index_job WHERE id=?",job);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("DELETE FROM ai_knowledge_version WHERE id=?",version);
    }
    // 校验领取条件后取得唯一、有限有效期的处理租约。
    List<KnowledgeIndexJobClaim> claim(String owner,LocalDateTime now){
        // 返回串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        return tx.execute(s->jobs.claimBatch(owner,1,now,now.plusSeconds(60)));
    }
    // 执行指定清理完成动作并返回可核验结果。
    KnowledgeIndexJobCompletionService completion(LocalDateTime now){
        // 返回KnowledgeIndexJobCompletionService 数据。
        return new KnowledgeIndexJobCompletionService(results,new JdbcKnowledgeChunkWriteRepository(jdbc),Clock.fixed(now.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
    }

    // 测试 expiredReclaimConsumesBudgetAndFencesOldOwnerBeforeNewOwnerCompletes：失败重试和对象删除次数不能超过持久化预算。
    @Test void expiredReclaimConsumesBudgetAndFencesOldOwnerBeforeNewOwnerCompletes(){
        // 计算并保存 current（本次读取的当前状态）：claim("new-owner",NOW).getFirst()（本 worker 持有的任务领取凭据、上传文件所有者标识）。
        var current=claim("new-owner",NOW).getFirst();
        // 检查本次读取的当前状态的记录标识；要求精确等于 job。
        assertThat(current.id()).isEqualTo(job);
        // 检查本次读取的当前状态的已消耗的重试次数；要求精确等于 1。
        assertThat(current.retryCount()).isEqualTo(1);
        // 检查本次读取的当前状态的索引流水线阶段；要求精确等于 KnowledgeIndexStage.VERIFY。
        assertThat(current.stage()).isEqualTo(KnowledgeIndexStage.VERIFY);
        // 检查本次读取的当前状态的租约失效时间；要求精确等于 NOW.plusSeconds(60)。
        assertThat(current.leaseUntil()).isEqualTo(NOW.plusSeconds(60));
        // 检查参数化 SQL 查询所得业务记录；要求精确等于 1。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(1);
        // 检查jobs中的周期续租任务，下方断言限定预期状态或数据。
        assertThat(jobs.heartbeat(job,"old-owner",NOW,NOW.plusSeconds(90))).isFalse();
        // 检查按任务、worker、有效租约及预期阶段比较更新下一阶段，下方断言限定预期状态或数据。
        assertThat(jobs.advanceStage(job,"old-owner",KnowledgeIndexStage.VERIFY,KnowledgeIndexStage.SWITCH_ALIAS,95,NOW)).isFalse();
        // 检查在当前状态和租约约束下登记处理失败，下方断言限定预期状态或数据。
        assertThat(results.fail(job,version,"old-owner","OLD_WORKER","safe",NOW)).isFalse();
        // 建立 old（old）：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
        var old=new KnowledgeIndexJobClaim(job,current.jobNo(),version,current.stage(),0,NOW);
        // 建立 chunks（知识片段集合）：固定样本或只读集合。
        var chunks=List.of(new KnowledgeIndexedChunk(1,1,1,10,"b".repeat(64),version+":1"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->tx.executeWithoutResult(s->completion(NOW).registerVerified(old,"old-owner",SOURCE,chunks))).isInstanceOf(RuntimeException.class);
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isZero();
        // 检查jobs中的周期续租任务，下方断言限定预期状态或数据。
        assertThat(jobs.heartbeat(job,"new-owner",NOW,NOW.plusSeconds(60))).isTrue();
        // 使用 tx 的 executeWithoutResult 处理当前参数，结果用于本段业务约束校验。
        tx.executeWithoutResult(s->completion(NOW).registerVerified(current,"new-owner",SOURCE,chunks));
        // 检查按任务、worker、有效租约及预期阶段比较更新下一阶段，下方断言限定预期状态或数据。
        assertThat(jobs.advanceStage(job,"new-owner",KnowledgeIndexStage.VERIFY,KnowledgeIndexStage.SWITCH_ALIAS,95,NOW)).isTrue();
        // 检查验证索引版本有效后，在租约保护下提交索引任务成功终态，下方断言限定预期状态或数据。
        assertThat(results.succeed(job,version,"old-owner",1,NOW)).isFalse();
        // 使用 tx 的 executeWithoutResult 处理当前参数，结果用于本段业务约束校验。
        tx.executeWithoutResult(s->completion(NOW).succeed(current,"new-owner",1));
        // 检查参数化 SQL 查询所得业务记录；要求精确等于 "SUCCEEDED"。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("SUCCEEDED");
        // 检查参数化 SQL 查询所得业务记录；要求精确等于 "INDEXING"。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("INDEXING");
        // 检查参数化 SQL 查询所得业务记录；要求精确等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isEqualTo(1);
    }

    // 测试 repeatedExpiryExhaustsSharedBudgetWithoutAnotherClaim：失败重试和对象删除次数不能超过持久化预算。
    @Test void repeatedExpiryExhaustsSharedBudgetWithoutAnotherClaim(){
        // 按明确的起止边界逐项遍历，检查当前页、字符、片段或向量下标。
        for(int retry=1;retry<=3;retry++){
            // 计算并保存 at（at）：NOW.plusSeconds(60L*(retry-1))。
            LocalDateTime at=NOW.plusSeconds(60L*(retry-1));
            // 计算并保存 c（c）：claim("replacement-"+retry,at)（本 worker 持有的任务领取凭据）。
            var c=claim("replacement-"+retry,at);
            // 检查c；要求精确等于 retryCount(at))（已消耗的重试次数）。
            assertThat(c).singleElement().satisfies(x->assertThat(x.retryCount()).isEqualTo(retryCount(at)));
            // 检查参数化 SQL 查询所得业务记录；要求精确等于 retry。
            assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(retry);
            // 检查claim("early",at.plusSeconds(59))（本 worker 持有的任务领取凭据），下方断言限定预期状态或数据。
            assertThat(claim("early",at.plusSeconds(59))).isEmpty();
        }
        // 计算并保存 terminalAt（terminalAt）：NOW.plusSeconds(180)。
        var terminalAt=NOW.plusSeconds(180);
        // 检查claim("fourth-replacement",terminalAt)（本 worker 持有的任务领取凭据），下方断言限定预期状态或数据。
        assertThat(claim("fourth-replacement",terminalAt)).isEmpty();
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        assertTerminal(terminalAt);
        // 检查仅在预期计数和可重试状态匹配时安排下次执行，下方断言限定预期状态或数据。
        assertThat(jobs.scheduleRetry(job,3,terminalAt.plusSeconds(30))).isFalse();
        // 检查jobs中的周期续租任务，下方断言限定预期状态或数据。
        assertThat(jobs.heartbeat(job,"replacement-3",terminalAt,terminalAt.plusSeconds(60))).isFalse();
        // 检查在当前状态和租约约束下登记处理失败，下方断言限定预期状态或数据。
        assertThat(results.fail(job,version,"replacement-3","OLD_WORKER","safe",terminalAt)).isFalse();
        // 检查claim("much-later",terminalAt.plusDays(1))（本 worker 持有的任务领取凭据），下方断言限定预期状态或数据。
        assertThat(claim("much-later",terminalAt.plusDays(1))).isEmpty();
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        assertTerminal(terminalAt);
    }
    // 测试 retryCount：重试的预算与幂等性符合约定。
    static int retryCount(LocalDateTime at){
        // 返回(int)(Duration.between(NOW,at).toSeconds()/60)+1。
        return (int)(Duration.between(NOW,at).toSeconds()/60)+1;
    }

    // 测试 pendingAndDueRetryKeepTheirAlreadyAssignedCounts：重试幂等性、退避时刻或允许条件符合约定。
    @Test void pendingAndDueRetryKeepTheirAlreadyAssignedCounts(){
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET status='PENDING',retry_count=2,lease_owner=NULL,lease_until=NULL WHERE id=?",job);
        // 检查claim("pending-owner",NOW)（本 worker 持有的任务领取凭据、上传文件所有者标识）；要求精确等于 2)。
        assertThat(claim("pending-owner",NOW)).singleElement().satisfies(c->assertThat(c.retryCount()).isEqualTo(2));
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET status='RETRY_WAIT',retry_count=3,lease_owner=NULL,lease_until=NULL,next_retry_at=? WHERE id=?",NOW.plusSeconds(30),job);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_version SET status='FAILED' WHERE id=?",version);
        // 检查claim("too-early",NOW)（本 worker 持有的任务领取凭据），下方断言限定预期状态或数据。
        assertThat(claim("too-early",NOW)).isEmpty();
        // 检查claim("last-attempt",NOW.plusSeconds(30))（本 worker 持有的任务领取凭据）；要求精确等于 3)。
        assertThat(claim("last-attempt",NOW.plusSeconds(30))).singleElement().satisfies(c->assertThat(c.retryCount()).isEqualTo(3));
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isNull();
        // 检查参数化 SQL 查询所得业务记录；要求精确等于 "INDEXING"。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("INDEXING");
    }

    // 测试 dependencyFailureAndLeaseExpiryConsumeTheSameBudget：租约领取、失效与旧持有者隔离符合约定。
    @Test void dependencyFailureAndLeaseExpiryConsumeTheSameBudget(){
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET lease_until=? WHERE id=?",NOW.plusSeconds(60),job);
        // 建立 original（original）：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
        var original=new KnowledgeIndexJobClaim(job,"LEASE-"+job,version,KnowledgeIndexStage.VERIFY,0,NOW.plusSeconds(60));
        // 检查本次业务参数的组合结果，下方断言限定预期状态或数据。
        assertThat(tx.<Boolean>execute(s->completion(NOW).retryAfterDependencyFailure(original,"old-owner","EMBEDDING_UNAVAILABLE"))).isTrue();
        // 计算并保存 firstDue（firstDue）：参数化 SQL 查询所得业务记录。
        var firstDue=jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);
        // 检查firstDue；要求精确等于 NOW.plusSeconds(30)。
        assertThat(firstDue).isEqualTo(NOW.plusSeconds(30));
        // 计算并保存 dependencyRetry（dependencyRetry）：claim("dependency-retry",firstDue).getFirst()（本 worker 持有的任务领取凭据）。
        var dependencyRetry=claim("dependency-retry",firstDue).getFirst();
        // 检查dependencyRetry的已消耗的重试次数；要求精确等于 1。
        assertThat(dependencyRetry.retryCount()).isEqualTo(1);
        // 计算并保存 expiredAt（expiredAt）：dependencyRetry的租约失效时间。
        var expiredAt=dependencyRetry.leaseUntil();
        // 计算并保存 reclaimed（reclaimed）：claim("expiry-retry",expiredAt).getFirst()（本 worker 持有的任务领取凭据）。
        var reclaimed=claim("expiry-retry",expiredAt).getFirst();
        // 检查reclaimed的已消耗的重试次数；要求精确等于 2。
        assertThat(reclaimed.retryCount()).isEqualTo(2);
        // 检查本次业务参数的组合结果，下方断言限定预期状态或数据。
        assertThat(tx.<Boolean>execute(s->completion(expiredAt).retryAfterDependencyFailure(reclaimed,"expiry-retry","EMBEDDING_UNAVAILABLE"))).isTrue();
        // 计算并保存 finalDue（finalDue）：参数化 SQL 查询所得业务记录。
        var finalDue=jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);
        // 检查finalDue；要求精确等于 expiredAt.plusSeconds(120)。
        assertThat(finalDue).isEqualTo(expiredAt.plusSeconds(120));
        // 计算并保存 last（last）：claim("final-budget-attempt",finalDue).getFirst()（本 worker 持有的任务领取凭据）。
        var last=claim("final-budget-attempt",finalDue).getFirst();
        // 检查last的已消耗的重试次数；要求精确等于 3。
        assertThat(last.retryCount()).isEqualTo(3);
        // 检查last中的租约失效时间，下方断言限定预期状态或数据。
        assertThat(claim("no-extra-budget",last.leaseUntil())).isEmpty();
        // 传入last的租约失效时间，供当前对象映射或边界校验使用。
        assertTerminal(last.leaseUntil());
        // 检查参数化 SQL 查询所得业务记录；要求精确等于 3。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(3);
    }

    // 测试 missingLeaseAtZeroBudgetTerminatesAndSourceDisableStillBlocksClaim：租约领取、失效与旧持有者隔离符合约定。
    @Test void missingLeaseAtZeroBudgetTerminatesAndSourceDisableStillBlocksClaim(){
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET max_retry=0,lease_until=NULL WHERE id=?",job);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_source SET status='DISABLED' WHERE id=?",SOURCE);
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 检查claim("disabled-source",NOW)（本 worker 持有的任务领取凭据、来源数据），下方断言限定预期状态或数据。
            assertThat(claim("disabled-source",NOW)).isEmpty();
            // 检查参数化 SQL 查询所得业务记录；要求精确等于 "RUNNING"。
            assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("RUNNING");
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally{
            // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
            jdbc.update("UPDATE ai_knowledge_source SET status='ENABLED' WHERE id=?",SOURCE);
        }
        // 检查claim("no-budget",NOW)（本 worker 持有的任务领取凭据），下方断言限定预期状态或数据。
        assertThat(claim("no-budget",NOW)).isEmpty();
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isZero();
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        assertTerminal(NOW);
    }

    // 测试 versionFailureWriteRejectionRollsBackTerminalJobAndCanRecover：故障保持明确错误与可恢复状态。
    @Test void versionFailureWriteRejectionRollsBackTerminalJobAndCanRecover(){
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET retry_count=3 WHERE id=?",job);
        // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        jdbc.execute("CREATE TRIGGER reject_lease_terminal BEFORE UPDATE ON ai_knowledge_version FOR EACH ROW BEGIN IF NEW.id="+version+" AND NEW.status='FAILED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic lease terminal rejection'; END IF; END");
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
            assertThatThrownBy(()->claim("terminal-writer",NOW)).isInstanceOf(RuntimeException.class);
            // 检查参数化 SQL 查询所得业务记录；要求精确等于 "RUNNING"。
            assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("RUNNING");
            // 检查参数化 SQL 查询所得业务记录；要求精确等于 "old-owner"。
            assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("old-owner");
            // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
            assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isNull();
            // 检查参数化 SQL 查询所得业务记录；要求精确等于 "INDEXING"。
            assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("INDEXING");
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally{
            // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
            jdbc.execute("DROP TRIGGER reject_lease_terminal");
        }
        // 检查claim("recovered-terminal-writer",NOW)（本 worker 持有的任务领取凭据），下方断言限定预期状态或数据。
        assertThat(claim("recovered-terminal-writer",NOW)).isEmpty();
        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
        assertTerminal(NOW);
    }

    // 测试 concurrentReclaimSkipsLockedJobAndConsumesBudgetOnce：失败重试和对象删除次数不能超过持久化预算。
    @Test void concurrentReclaimSkipsLockedJobAndConsumesBudgetOnce()throws Exception{
        // 建立 entered（entered）：并发测试同步信号。
        var entered=new CountDownLatch(1);
        // 建立 release（release）：并发测试同步信号。
        var release=new CountDownLatch(1);
        // 计算并保存 executor（任务执行器）：Executors.newSingleThreadExecutor()。
        var executor=Executors.newSingleThreadExecutor();
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 建立 first（第一次处理结果）：本次业务参数的组合结果。
            var first=executor.submit(()->tx.execute(s->{var c=jobs.claimBatch("first-owner",1,NOW,NOW.plusSeconds(60));entered.countDown();try{if(!release.await(10,TimeUnit.SECONDS))throw new IllegalStateException("synthetic release timeout");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}return c;}));
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try{
                // 检查entered.await(5,TimeUnit.SECONDS)，下方断言限定预期状态或数据。
                assertThat(entered.await(5,TimeUnit.SECONDS)).isTrue();
                // 检查claim("second-owner",NOW)（本 worker 持有的任务领取凭据、第二次处理结果、上传文件所有者标识），下方断言限定预期状态或数据。
                assertThat(claim("second-owner",NOW)).isEmpty();
            }
            // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
            finally{
                // 发出测试同步信号，允许另一阶段继续运行。
                release.countDown();
            }
            // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1)。
            assertThat(first.get(5,TimeUnit.SECONDS)).singleElement().satisfies(c->assertThat(c.retryCount()).isEqualTo(1));
            // 检查参数化 SQL 查询所得业务记录；要求精确等于 "first-owner"。
            assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("first-owner");
            // 检查参数化 SQL 查询所得业务记录；要求精确等于 1。
            assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(1);
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally{
            // 发出测试同步信号，允许另一阶段继续运行。
            release.countDown();
            // 使用 任务执行器 的 shutdownNow 处理当前参数，结果用于本段业务约束校验。
            executor.shutdownNow();
        }
    }
    // 核对任务与知识版本同时处于预期终态。
    void assertTerminal(LocalDateTime at){
        // 计算并保存 row（数据库行）：参数化 SQL 查询所得业务记录。
        var row=jdbc.queryForMap("SELECT status,error_code,error_message,lease_owner,lease_until,heartbeat_at,next_retry_at,finished_at FROM ops_index_job WHERE id=?",job);
        // 检查数据库行，下方断言限定预期状态或数据。
        assertThat(row).containsEntry("status","FAILED").containsEntry("error_code","KNOWLEDGE_LEASE_EXPIRED").containsEntry("lease_owner",null).containsEntry("lease_until",null).containsEntry("heartbeat_at",null).containsEntry("next_retry_at",null);
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 "Knowledge index worker lease expired and the retry budget is exhausted."。
        assertThat(row.get("error_message")).isEqualTo("Knowledge index worker lease expired and the retry budget is exhausted.");
        // 检查参数化 SQL 查询所得业务记录；要求精确等于 at。
        assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isEqualTo(at);
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForMap("SELECT status,error_code FROM ai_knowledge_version WHERE id=?",version)).containsEntry("status","FAILED").containsEntry("error_code","KNOWLEDGE_LEASE_EXPIRED");
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isZero();
    }
}
