// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 KnowledgeIndexJobPage：封装KnowledgeIndexJob查询的一页条目、总条数及分页边界。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage;
// 引入 KnowledgeIndexJobQuery：承载KnowledgeIndexJob经校验的筛选条件与有界分页参数。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobQuery;
// 引入 KnowledgeIndexJobSummary：索引任务阶段、进度、重试预算、故障和时间信息。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
// 引入 KnowledgeIndexStage：定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
// 引入 JdbcKnowledgeIndexJobRepository：用 SQL 完成任务查询、带租约领取、续租、阶段比较更新和预算内重试，失效重领消耗共享重试预算。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobRepository;
// 引入 Files：本地临时文件、字符编码及字节处理。
import java.nio.file.Files;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
// 引入 Connection：Connection 提供的类型或方法支持。
import java.sql.Connection;
// 引入 DriverManager：DriverManager 提供的类型或方法支持。
import java.sql.DriverManager;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 Flyway：Flyway 提供的类型或方法支持。
import org.flywaydb.core.Flyway;
// 引入 AfterAll：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.AfterAll;
// 引入 AfterEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.AfterEach;
// 引入 BeforeAll：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeAll;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 FileSystemResource：FileSystemResource 提供的类型或方法支持。
import org.springframework.core.io.FileSystemResource;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 DriverManagerDataSource：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.datasource.DriverManagerDataSource;
// 引入 ScriptUtils：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.datasource.init.ScriptUtils;
// 引入 MySQLContainer：隔离数据库或对象存储测试容器。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container：隔离数据库或对象存储测试容器。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers：隔离数据库或对象存储测试容器。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入 DockerImageName：隔离数据库或对象存储测试容器。
import org.testcontainers.utility.DockerImageName;

// 由测试框架管理隔离依赖容器。
@Testcontainers
// 验证KnowledgeIndexJobRepository的正常路径、边界与失败保护。
class KnowledgeIndexJobRepositoryIT {

    // 计算并保存 JOB_ID（JOB_ID）：88146004L。
    private static final long JOB_ID = 88146004L;
    // 计算并保存 VERSION_ID（VERSION_ID）：88146003L。
    private static final long VERSION_ID = 88146003L;
    // 声明或接收 jdbc：JDBC 数据库访问器。
    private static JdbcTemplate jdbc;
    // 声明或接收 repository：持久化访问接口。
    private static JdbcKnowledgeIndexJobRepository repository;

    // 声明当前集成测试使用的隔离容器。
    @Container
    // 建立 MYSQL（MYSQL）：MySQLContainer 数据。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 校验请求或文件内容并转换为业务可用的数据结构。
            DockerImageName.parse("mysql:8.0.36"))
            // 为当前测试容器使用独立业务数据库。
            .withDatabaseName("smart_mall_knowledge_job_query_it")
            // 配置隔离测试数据库使用的样本登录参数。
            .withUsername("smart_mall_test")
            // 配置隔离测试数据库使用的样本登录参数。
            .withPassword("smart_mall_test_password");

    // 本测试类执行前准备共享容器或样本。
    @BeforeAll
    // 执行测试库迁移并装入业务断言所需样本。
    static void migrateAndSeed() throws Exception {
        // 使用 Flyway 的 configure 处理当前参数，结果用于本段业务约束校验。
        Flyway.configure()
                // 读取MYSQL提供的 getJdbcUrl 值，供当前校验或结果映射使用。
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 从项目迁移资源初始化测试库，并禁用清理或变量替换等非预期行为。
                .locations("classpath:db/migration")
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .placeholderReplacement(false)
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .cleanDisabled(true)
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .load()
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .migrate();
        // 计算并保存 backend（backend）：locateFromBackend(".")。
        Path backend = locateFromBackend(".");
        // 使用 backend 的 resolve 处理当前参数，结果用于本段业务约束校验。
        load(backend.resolve("deploy/seed/catalog-demo.sql"));
        // 使用 backend 的 resolve 处理当前参数，结果用于本段业务约束校验。
        load(backend.resolve("deploy/seed/knowledge-demo.sql"));
        // 更新 jdbc（JDBC 数据库访问器）为JdbcTemplate 数据。
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                // 读取MYSQL提供的 getJdbcUrl 值，供当前校验或结果映射使用。
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()));
        // 按身份和预期状态条件更新 ai_knowledge_version，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbc.update("""
                INSERT INTO ai_knowledge_version
                    (id, source_id, version_no, file_id, content_hash, status)
                VALUES (?, 88041001, 3, 88031002, UNHEX(SHA2('query-it-version', 256)), 'FAILED')
                """, VERSION_ID);
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbc.update("""
                INSERT INTO ops_index_job
                    (id, job_no, idempotency_key, job_type, knowledge_version_id,
                     stage, status, progress_percent, retry_count, max_retry, error_code, requested_by)
                VALUES (?, ?, UNHEX(?), 'KNOWLEDGE_INDEX', ?, 'PARSE', 'FAILED', 20, 1, 3,
                        'DOCUMENT_PARSE_FAILED', ?)
                """, JOB_ID, "KB-QUERY-IT-004",
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                // 提供固定测试任务或版本标识、流水线状态和有界分页参数。
                VERSION_ID, 88000001L);
        // 更新 repository（持久化访问接口）为JdbcKnowledgeIndexJobRepository 数据。
        repository = new JdbcKnowledgeIndexJobRepository(jdbc);
    }

    // 本测试类结束后释放本类测试资源。
    @AfterAll
    // 基于确认的文件指纹执行有租约和预算保护的上传清理。
    static void cleanup() {
        // 根据JDBC 数据库访问器判断是否进入本分支（jdbc != null)）。
        if (jdbc != null) {
            // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
            jdbc.update("DELETE FROM ops_index_job WHERE id = ?", JOB_ID);
            // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
            jdbc.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
        }
    }

    // 每个测试后恢复本用例改动的状态。
    @AfterEach
    // 把任务恢复为可测试重试的失败状态。
    void resetFailedJob() {
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        jdbc.update("""
                UPDATE ops_index_job
                   SET stage = 'PARSE', status = 'FAILED', progress_percent = 20,
                       knowledge_version_id = ?, retry_count = 1, next_retry_at = NULL,
                       error_code = 'DOCUMENT_PARSE_FAILED', finished_at = NULL,
                       lease_owner = NULL, lease_until = NULL, heartbeat_at = NULL
                 WHERE id = ?
                """, VERSION_ID, JOB_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_version SET status = 'FAILED' WHERE id = ?", VERSION_ID);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证按知识版本和任务状态筛选返回对应索引任务。
    void findsKnowledgeIndexJobWithVersionAndStatusFilters() {
        // 建立 page（页码）：根据业务可见性与可选条件查询总数和一页数据。
        KnowledgeIndexJobPage page = repository.findPage(new KnowledgeIndexJobQuery(
                // 提供固定测试任务或版本标识、流水线状态和有界分页参数。
                VERSION_ID, "FAILED", "PARSE", 1, 20));

        // 检查页码的总量；要求精确等于 1。
        assertThat(page.total()).isEqualTo(1);
        // 检查页码的本页返回条目，下方断言限定预期状态或数据。
        assertThat(page.items()).singleElement().satisfies(job -> {
            // 检查job的记录标识；要求精确等于 JOB_ID。
            assertThat(job.id()).isEqualTo(JOB_ID);
            // 检查job的索引任务业务编号；要求精确等于 "KB-QUERY-IT-004"。
            assertThat(job.jobNo()).isEqualTo("KB-QUERY-IT-004");
            // 检查job的知识版本标识；要求精确等于 VERSION_ID。
            assertThat(job.versionId()).isEqualTo(VERSION_ID);
            // 检查job的索引任务完成百分比；要求精确等于 20。
            assertThat(job.progressPercent()).isEqualTo(20);
            // 检查job的稳定业务错误码；要求精确等于 "DOCUMENT_PARSE_FAILED"。
            assertThat(job.errorCode()).isEqualTo("DOCUMENT_PARSE_FAILED");
        }
        );
    }

    // 标记独立业务场景测试。
    @Test
    // 验证索引任务管理查询不包含其他业务类型任务。
    void excludesNonKnowledgeIndexJobs() {
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbc.update("""
                INSERT INTO ops_index_job
                    (id, job_no, idempotency_key, job_type, product_id, stage, status, requested_by)
                VALUES (?, ?, UNHEX(?), 'PRODUCT_UPSERT', ?, 'PENDING', 'PENDING', ?)
                """, JOB_ID + 1, "KB-QUERY-IT-PRODUCT",
                "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789",
                // 声明 88000001L，承载当前方法或结果结构的对应业务数据。
                88010001L, 88000001L);
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 建立 page（页码）：根据业务可见性与可选条件查询总数和一页数据。
            KnowledgeIndexJobPage page = repository.findPage(new KnowledgeIndexJobQuery(
                    // 声明 null，承载当前方法或结果结构的对应业务数据。
                    null, null, null, 1, 100));
            // 检查页码的本页返回条目，下方断言限定预期状态或数据。
            assertThat(page.items()).extracting(job -> job.id()).contains(JOB_ID)
                    // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                    .doesNotContain(JOB_ID + 1);
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally {
            // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
            jdbc.update("DELETE FROM ops_index_job WHERE id = ?", JOB_ID + 1);
        }
    }

    // 标记独立业务场景测试。
    @Test
    // 验证详情只返回未删除知识源下可见的知识索引任务。
    void findsDetailOnlyForVisibleKnowledgeIndexJob() {
        // 计算并保存 detail（查询详情）：按业务可见性读取指定索引任务详情。
        KnowledgeIndexJobSummary detail = repository.findDetail(JOB_ID);

        // 检查查询详情，下方断言限定预期状态或数据。
        assertThat(detail).isNotNull();
        // 检查查询详情的记录标识；要求精确等于 JOB_ID。
        assertThat(detail.id()).isEqualTo(JOB_ID);
        // 检查查询详情的业务状态；要求精确等于 "FAILED"。
        assertThat(detail.status()).isEqualTo("FAILED");
        // 检查按业务可见性读取指定索引任务详情，下方断言限定预期状态或数据。
        assertThat(repository.findDetail(JOB_ID + 999_999L)).isNull();
    }

    // 标记独立业务场景测试。
    @Test
    // 验证阶段更新必须命中预期旧阶段，过期快照无法重复推进。
    void advancesStageWithCompareAndSetAndRejectsStaleStage() {
        // 计算并保存 now（当前 UTC 时间）：LocalDateTime.of(2026, 10, 10, 12, 0)。
        LocalDateTime now = LocalDateTime.of(2026, 10, 10, 12, 0);
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        jdbc.update("""
                UPDATE ops_index_job
                   SET stage = 'PENDING', status = 'RUNNING', progress_percent = 0,
                       lease_owner = 'worker-a', lease_until = ?, heartbeat_at = ?,
                       finished_at = NULL
                 WHERE id = ?
                """, now.plusSeconds(60), now, JOB_ID);

        // 检查按任务、worker、有效租约及预期阶段比较更新下一阶段，下方断言限定预期状态或数据。
        assertThat(repository.advanceStage(JOB_ID, "worker-a", KnowledgeIndexStage.PENDING,
                // 声明 15，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.PARSE, 15, now)).isTrue();
        // 检查按任务、worker、有效租约及预期阶段比较更新下一阶段，下方断言限定预期状态或数据。
        assertThat(repository.advanceStage(JOB_ID, "worker-b", KnowledgeIndexStage.PENDING,
                // 声明 35，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.SPLIT, 35, now)).isFalse();
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT stage FROM ops_index_job WHERE id = ?",
                // 声明 JOB_ID，承载当前方法或结果结构的对应业务数据。
                String.class, JOB_ID)).isEqualTo("PARSE");
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT progress_percent FROM ops_index_job WHERE id = ?",
                // 声明 JOB_ID，承载当前方法或结果结构的对应业务数据。
                Integer.class, JOB_ID)).isEqualTo(15);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 schedulesRetryWithCompareAndSetAndRejectsSecondAttempt：重试幂等性、退避时刻或允许条件符合约定。
    void schedulesRetryWithCompareAndSetAndRejectsSecondAttempt() {
        // 计算并保存 nextRetryAt（允许下次重试的时间）：java.time.LocalDateTime.of(2026, 10, 9, 12, 0)。
        var nextRetryAt = java.time.LocalDateTime.of(2026, 10, 9, 12, 0);

        // 检查仅在预期计数和可重试状态匹配时安排下次执行，下方断言限定预期状态或数据。
        assertThat(repository.scheduleRetry(JOB_ID, 1, nextRetryAt)).isTrue();
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?",
                // 声明 JOB_ID，承载当前方法或结果结构的对应业务数据。
                String.class, JOB_ID)).isEqualTo("RETRY_WAIT");
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id = ?",
                // 声明 JOB_ID，承载当前方法或结果结构的对应业务数据。
                Integer.class, JOB_ID)).isEqualTo(2);
        // 检查仅在预期计数和可重试状态匹配时安排下次执行，下方断言限定预期状态或数据。
        assertThat(repository.scheduleRetry(JOB_ID, 1, nextRetryAt)).isFalse();
    }

    // 标记独立业务场景测试。
    @Test
    // 验证领取等待任务后只有当前唯一 worker 能成功续租。
    void claimsPendingJobAndRenewsOnlyForCurrentWorker() {
        // 计算并保存 now（当前 UTC 时间）：LocalDateTime.of(2026, 10, 10, 12, 0)。
        LocalDateTime now = LocalDateTime.of(2026, 10, 10, 12, 0);
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        jdbc.update("""
                UPDATE ops_index_job
                   SET stage = 'PARSE', status = 'PENDING', next_retry_at = NULL,
                       finished_at = NULL, lease_owner = NULL, lease_until = NULL,
                       heartbeat_at = NULL
                 WHERE id = ?
                """, JOB_ID);

        // 计算并保存 claims（本轮成功领取的任务）：锁定并领取到期任务，对失效执行重领计入共享预算。
        var claims = repository.claimBatch("worker-a", 10, now, now.plusSeconds(60));

        // 检查本轮成功领取的任务，下方断言限定预期状态或数据。
        assertThat(claims).singleElement().satisfies(claim -> {
            // 检查本 worker 持有的任务领取凭据的记录标识；要求精确等于 JOB_ID。
            assertThat(claim.id()).isEqualTo(JOB_ID);
            // 检查本 worker 持有的任务领取凭据的索引流水线阶段；要求精确等于 KnowledgeIndexStage.PARSE。
            assertThat(claim.stage()).isEqualTo(KnowledgeIndexStage.PARSE);
            // 检查本 worker 持有的任务领取凭据的租约失效时间；要求精确等于 now.plusSeconds(60)（当前 UTC 时间）。
            assertThat(claim.leaseUntil()).isEqualTo(now.plusSeconds(60));
        }
        );
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?",
                // 声明 JOB_ID，承载当前方法或结果结构的对应业务数据。
                String.class, JOB_ID)).isEqualTo("RUNNING");
        // 检查持久化访问接口中的周期续租任务，下方断言限定预期状态或数据。
        assertThat(repository.heartbeat(JOB_ID, "worker-a", now.plusSeconds(10),
                // 使用 当前 UTC 时间 的 plusSeconds 处理当前参数，结果用于本段业务约束校验。
                now.plusSeconds(70))).isTrue();
        // 检查持久化访问接口中的周期续租任务，下方断言限定预期状态或数据。
        assertThat(repository.heartbeat(JOB_ID, "worker-b", now.plusSeconds(11),
                // 使用 当前 UTC 时间 的 plusSeconds 处理当前参数，结果用于本段业务约束校验。
                now.plusSeconds(71))).isFalse();
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 reclaimsExpiredRunningLease：租约领取、失效与旧持有者隔离符合约定。
    void reclaimsExpiredRunningLease() {
        // 计算并保存 now（当前 UTC 时间）：LocalDateTime.of(2026, 10, 10, 12, 0)。
        LocalDateTime now = LocalDateTime.of(2026, 10, 10, 12, 0);
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        jdbc.update("""
                UPDATE ops_index_job
                   SET stage = 'SPLIT', status = 'RUNNING', next_retry_at = NULL,
                       lease_owner = 'dead-worker', lease_until = ?, heartbeat_at = ?,
                       finished_at = NULL
                 WHERE id = ?
                """, now.minusSeconds(1), now.minusSeconds(30), JOB_ID);

        // 计算并保存 claims（本轮成功领取的任务）：锁定并领取到期任务，对失效执行重领计入共享预算。
        var claims = repository.claimBatch("worker-b", 1, now, now.plusSeconds(60));

        // 检查本轮成功领取的任务，下方断言限定预期状态或数据。
        assertThat(claims).singleElement().satisfies(claim ->
                {
                    // 检查本 worker 持有的任务领取凭据的索引流水线阶段；要求精确等于 KnowledgeIndexStage.SPLIT。
                    assertThat(claim.stage()).isEqualTo(KnowledgeIndexStage.SPLIT);
                    // 检查本 worker 持有的任务领取凭据的已消耗的重试次数；要求精确等于 2。
                    assertThat(claim.retryCount()).isEqualTo(2);
                }
                );
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id = ?",
                // 声明 JOB_ID，承载当前方法或结果结构的对应业务数据。
                String.class, JOB_ID)).isEqualTo("worker-b");
    }

    // 标记独立业务场景测试。
    @Test
    // 验证已发布 ACTIVE 的版本不会再次被后台索引领取。
    void neverClaimsPublishedActiveVersion() {
        // 计算并保存 now（当前 UTC 时间）：LocalDateTime.of(2026, 10, 11, 12, 0)。
        LocalDateTime now = LocalDateTime.of(2026, 10, 11, 12, 0);
        // Use the existing published seed as an explicit negative case. Worker
        // lifecycle tests above use their own unpublished version instead.
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbc.update("""
                UPDATE ops_index_job SET knowledge_version_id = 88042002,
                    status = 'PENDING', stage = 'PARSE'
                WHERE id = ?
                """, JOB_ID);
        // 检查锁定并领取到期任务，对失效执行重领计入共享预算，下方断言限定预期状态或数据。
        assertThat(repository.claimBatch("active-version-worker", 10, now, now.plusSeconds(60)))
                // 断言没有返回任何条目。
                .isEmpty();
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id = 88042002",
                // 将数据库标量读取为文本，并核对版本保持预期生效状态。
                String.class)).isEqualTo("ACTIVE");
    }

    // 标记独立业务场景测试。
    @Test
    // 验证知识源停用后其等待任务不可被领取。
    void doesNotClaimPendingJobForDisabledKnowledgeSource() {
        // 计算并保存 now（当前 UTC 时间）：LocalDateTime.of(2026, 10, 11, 12, 0)。
        LocalDateTime now = LocalDateTime.of(2026, 10, 11, 12, 0);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_source SET status = 'DISABLED' WHERE id = ?", 88041001L);
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
            jdbc.update("""
                    UPDATE ops_index_job
                       SET stage = 'PARSE', status = 'PENDING', next_retry_at = NULL,
                           finished_at = NULL, lease_owner = NULL, lease_until = NULL,
                           heartbeat_at = NULL
                     WHERE id = ?
                    """, JOB_ID);

            // 检查锁定并领取到期任务，对失效执行重领计入共享预算，下方断言限定预期状态或数据。
            assertThat(repository.claimBatch("worker-disabled", 10, now, now.plusSeconds(60)))
                    // 断言没有返回任何条目。
                    .isEmpty();
            // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
            assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?",
                    // 声明 JOB_ID，承载当前方法或结果结构的对应业务数据。
                    String.class, JOB_ID)).isEqualTo("PENDING");
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally {
            // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
            jdbc.update("UPDATE ai_knowledge_source SET status = 'ENABLED' WHERE id = ?", 88041001L);
        }
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 retryRejectsDisabledAndDeletedSources：重试的预算与幂等性符合约定。
    void retryRejectsDisabledAndDeletedSources() {
        // 计算并保存 next（next）：LocalDateTime.of(2026,10,28,12,0)。
        var next = LocalDateTime.of(2026,10,28,12,0);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_source SET status='DISABLED' WHERE id=88041001");
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 检查仅在预期计数和可重试状态匹配时安排下次执行，下方断言限定预期状态或数据。
            assertThat(repository.scheduleRetry(JOB_ID,1,next)).isFalse();
            // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
            jdbc.update("UPDATE ai_knowledge_source SET status='ENABLED',deleted_at=UTC_TIMESTAMP(3) WHERE id=88041001");
            // 检查读取可用于重试判定的任务状态和预算，下方断言限定预期状态或数据。
            assertThat(repository.findRetryState(JOB_ID)).isNull();
            // 检查仅在预期计数和可重试状态匹配时安排下次执行，下方断言限定预期状态或数据。
            assertThat(repository.scheduleRetry(JOB_ID,1,next)).isFalse();
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally {
            // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
            jdbc.update("UPDATE ai_knowledge_source SET status='ENABLED',deleted_at=NULL WHERE id=88041001");
        }
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 retryRejectsPublishedVersionAndDoneStage：重试的预算与幂等性符合约定。
    void retryRejectsPublishedVersionAndDoneStage() {
        // 计算并保存 next（next）：LocalDateTime.of(2026,10,28,12,0)。
        var next = LocalDateTime.of(2026,10,28,12,0);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET knowledge_version_id=88042002 WHERE id=?", JOB_ID);
        // 检查仅在预期计数和可重试状态匹配时安排下次执行，下方断言限定预期状态或数据。
        assertThat(repository.scheduleRetry(JOB_ID,1,next)).isFalse();
        // 检查参数化 SQL 查询所得业务记录；要求精确等于 "ACTIVE"。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=88042002",String.class)).isEqualTo("ACTIVE");
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ops_index_job SET knowledge_version_id=?,stage='DONE' WHERE id=?", VERSION_ID,JOB_ID);
        // 检查仅在预期计数和可重试状态匹配时安排下次执行，下方断言限定预期状态或数据。
        assertThat(repository.scheduleRetry(JOB_ID,1,next)).isFalse();
    }

    // 读取测试迁移或样本 SQL 资源。
    private static void load(Path seed) throws Exception {
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (Connection connection = DriverManager.getConnection(
                // 读取MYSQL提供的 getJdbcUrl 值，供当前校验或结果映射使用。
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            // 使用 ScriptUtils 的 executeSqlScript 处理当前参数，结果用于本段业务约束校验。
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(seed));
        }
    }

    // 从当前目录向上定位后端工程根目录，读取项目迁移与测试资源。
    private static Path locateFromBackend(String relativePath) {
        // 计算并保存 workingDirectory（workingDirectory）：Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize()。
        Path workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        // 计算并保存 fromModule（fromModule）：workingDirectory.resolve("../").resolve(relativePath).normalize()。
        Path fromModule = workingDirectory.resolve("../").resolve(relativePath).normalize();
        // 计算并保存 fromBackend（fromBackend）：workingDirectory.resolve(relativePath).normalize()。
        Path fromBackend = workingDirectory.resolve(relativePath).normalize();
        // 返回探测对象是否存在，仅明确的不存在结果返回 false。
        return Files.exists(fromModule) ? fromModule : fromBackend;
    }
}
