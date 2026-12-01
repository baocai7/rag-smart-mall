// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.ProductIndexFailure;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.ProductIndexStore.WriteOutcome;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.ProductOutboxClaim;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.ProductOutboxCompletionService;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.application.ProductSearchVersionService;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.infrastructure.JdbcProductSearchVersionRepository;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.JdbcProductOutboxRepository;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.Path;
// 引入 Java 独立数据库连接和 SQL 故障控制工具。
import java.sql.DriverManager;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.LocalDateTime;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.ZoneOffset;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.List;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.CountDownLatch;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.Executors;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.TimeUnit;
// 引入数据库迁移工具，使用项目真实表结构和约束。
import org.flywaydb.core.Flyway;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.BeforeAll;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.BeforeEach;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.Test;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.core.io.FileSystemResource;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.jdbc.datasource.DriverManagerDataSource;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.jdbc.datasource.init.ScriptUtils;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.support.TransactionTemplate;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.TransactionDefinition;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 用独立真实 MySQL 验证租约与事务，测试不读取开发数据卷或开发认证信息。
/** Real MySQL leases and transactions; developer volumes and credentials are never used. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证商品 Outbox 的领取、租约与确认事务的集成行为。
class ProductOutboxRepositoryIT {
    // 保存 第一条测试事件主键，供本类场景共享。
    private static final long FIRST = 88070001L;
    // 保存 第二条测试事件主键，供本类场景共享。
    private static final long SECOND = FIRST + 1;
    // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 12, 12, 0);

    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("product_outbox_it").withUsername("outbox_test").withPassword("test_password")
            // 设置容器启动参数。
            .withCommand("--log-bin-trust-function-creators=1");
    // 保存 直接核对数据库事实的 JDBC 模板，供本类场景共享。
    private static JdbcTemplate jdbc;
    // 保存 事务边界控制器，供本类场景共享。
    private static TransactionTemplate tx;
    // 保存 被测持久化仓储，供本类场景共享。
    private static JdbcProductOutboxRepository repository;
    // 保存 索引完成确认服务，供本类场景共享。
    private static ProductOutboxCompletionService completion;

    // 在本类所有用例前初始化共享依赖。
    @BeforeAll
    // 初始化共享测试依赖、数据库结构和客户端。
    static void setup() throws Exception {
        // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
                .locations("classpath:db/migration").placeholderReplacement(false).target("9")
                // 在测试数据库连接上执行指定项目合成 SQL 文件。
                .cleanDisabled(true).load().migrate();
        // 在独立数据库连接范围内执行操作，结束时自动释放连接。
        try (var connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            // 确定当前场景的验收证据或合成资源文件路径。
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(Path.of("../deploy/seed/catalog-demo.sql")));
        }
        // 创建连接测试 MySQL 的数据源。
        var dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        // 创建直接核对数据库事实的 SQL 模板。
        jdbc = new JdbcTemplate(dataSource);
        // 读取Outbox 事件的实际数据库事实，作为接口返回值之外的核对依据。
        int existingEvents = jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event", Integer.class);
        // 配置本次知识附件清理场景的依赖与故障控制。
        var latest = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                // 关闭 SQL 占位替换并禁用迁移清库，避免误改脚本文本或数据库结构。
                .placeholderReplacement(false).cleanDisabled(true).load();
        // 断言 latest.migrate().migrationsExecuted等于 6。
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(6);
        // 断言 latest.migrate().migrationsExecuted为零。
        assertThat(latest.migrate().migrationsExecuted).isZero();
        // 断言 flyway_schema_history 表的 version 查询值恰好按顺序包含 "10", "11", "12", "13", "14", "15"。
        assertThat(jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success = 1 "
                // 补充当前表达式的条件或值，使该测试分支与前面的业务状态对应。
                + "AND version IN ('10','11','12','13','14','15') ORDER BY installed_rank", String.class))
                // 断言 上一行选定的业务结果恰好按顺序包含 "10", "11", "12", "13", "14", "15"。
                .containsExactly("10", "11", "12", "13", "14", "15");
        // 断言 Outbox 事件记录数等于 existingEvents。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event", Integer.class)).isEqualTo(existingEvents);
        // 建立显式 Spring 事务边界。
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        // 使用 READ_COMMITTED 隔离级别，让后续语句可以观察独立提交的权限变化。
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        // 创建 JdbcProductOutboxRepository，通过真实 SQL 读取或写入相应业务记录。
        repository = new JdbcProductOutboxRepository(jdbc);
        // 组合任务仓储与搜索确认服务，使事件、任务和商品确认版本在同一事务提交。
        completion = new ProductOutboxCompletionService(repository,
                // 装配搜索版本确认服务，只在索引结果被核对后推进 MySQL 确认版本。
                new ProductSearchVersionService(new JdbcProductSearchVersionRepository(jdbc)));
    }

    // 在每个用例前准备隔离状态。
    @BeforeEach
    // 重置当前用例的数据库、故障开关或服务状态。
    void reset() {
        // 撤销本用例安装的故障触发器，让后续数据库写入恢复正常。
        jdbc.execute("DROP TRIGGER IF EXISTS fail_product_index_job_insert");
        // 撤销本用例安装的故障触发器，让后续数据库写入恢复正常。
        jdbc.execute("DROP TRIGGER IF EXISTS fail_product_index_job_update");
        // 移除索引任务中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ops_index_job WHERE job_type IN ('PRODUCT_UPSERT','PRODUCT_DELETE')");
        // 移除Outbox 事件中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ops_outbox_event WHERE id IN (88970001,88970002)");
        // 更新Outbox 事件的 status = 'NEW', next_attempt_at = ?，构造当前测试需要的状态或故障条件。
        jdbc.update("""
                UPDATE ops_outbox_event SET status = 'PUBLISHED', retry_count = 0,
                  lease_owner = NULL, lease_token = NULL, lease_until = NULL, heartbeat_at = NULL,
                  processed_at = NULL, last_error = NULL
                """);
        // 更新Outbox 事件的 status = 'NEW', next_attempt_at = ?，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_outbox_event SET status = 'NEW', next_attempt_at = ? WHERE id = ?", NOW, FIRST);
        // 更新商品的 version = 2, search_version = 0，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE mall_product SET version = 2, search_version = 0 WHERE id = 88010001");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证新 Outbox 事件与索引任务只被同一轮领取一次。
    void newEventAndIndexJobAreClaimedExactlyOnce() {
        // 按当前租约规则领取待处理任务。
        var claim = claim("worker-a", NOW).getFirst();
        // 断言 claim.outboxId()等于 FIRST。
        assertThat(claim.outboxId()).isEqualTo(FIRST);
        // 断言 claim.aggregateVersion()等于 2。
        assertThat(claim.aggregateVersion()).isEqualTo(2);
        // 断言 claim.retryCount()为零。
        assertThat(claim.retryCount()).isZero();
        // 断言 claim.leaseToken()的数量为 36。
        assertThat(claim.leaseToken()).hasSize(36);
        // 断言 status(FIRST)等于 "PROCESSING"。
        assertThat(status(FIRST)).isEqualTo("PROCESSING");
        // 断言 jobStatus(claim)等于 "RUNNING"。
        assertThat(jobStatus(claim)).isEqualTo("RUNNING");
        // 断言 claim("worker-b", NOW)为空集合或空值。
        assertThat(claim("worker-b", NOW)).isEmpty();
        // 断言 索引任务记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job", Integer.class)).isEqualTo(1);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证旧租约到期后即使复用相同工作线程名，旧令牌仍不能提交。
    void expiredLeaseIsFencedEvenWhenTheSameWorkerNameIsReused() {
        // 按当前租约规则领取待处理任务。
        var old = claim("same-worker", NOW).getFirst();
        // 按当前租约规则领取待处理任务。
        var current = claim("same-worker", NOW.plusSeconds(61)).getFirst();
        // 断言 current.leaseToken()不等于 old.leaseToken()。
        assertThat(current.leaseToken()).isNotEqualTo(old.leaseToken());
        // 断言 current.jobId()等于 old.jobId()。
        assertThat(current.jobId()).isEqualTo(old.jobId());
        // 断言 current.retryCount()等于 1。
        assertThat(current.retryCount()).isEqualTo(1);
        // 断言 heartbeat(old, "same-worker", NOW.plusSeconds(62))为假。
        assertThat(heartbeat(old, "same-worker", NOW.plusSeconds(62))).isFalse();
        // 断言 fail(old, "same-worker", ProductIndexFailure.INDEX_UNAVAILABLE, NOW.plusSeconds(62))为假。
        assertThat(fail(old, "same-worker", ProductIndexFailure.INDEX_UNAVAILABLE, NOW.plusSeconds(62))).isFalse();
        // 断言 heartbeat(current, "same-worker", NOW.plusSeconds(62))为真。
        assertThat(heartbeat(current, "same-worker", NOW.plusSeconds(62))).isTrue();
        // 断言 索引任务记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job", Integer.class)).isEqualTo(1);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证心跳续期必须同时匹配当前所有者、令牌和未过期租约。
    void heartbeatRequiresCurrentUnexpiredOwnerAndToken() {
        // 按当前租约规则领取待处理任务。
        var claim = claim("worker-a", NOW).getFirst();
        // 断言 heartbeat(claim, "worker-b", NOW.plusSeconds(1))为假。
        assertThat(heartbeat(claim, "worker-b", NOW.plusSeconds(1))).isFalse();
        // 断言 heartbeat(claim, "worker-a", NOW.plusSeconds(10))为真。
        assertThat(heartbeat(claim, "worker-a", NOW.plusSeconds(10))).isTrue();
        // 断言 heartbeat(claim, "worker-a", NOW.plusSeconds(70))为假。
        assertThat(heartbeat(claim, "worker-a", NOW.plusSeconds(70))).isFalse();
        // 断言 Outbox 事件的 lease_until 查询值等于 NOW.plusSeconds(70)。
        assertThat(jdbc.queryForObject("SELECT lease_until FROM ops_outbox_event WHERE id = ?",
                // 断言 上一行选定的业务结果等于 NOW.plusSeconds(70)。
                LocalDateTime.class, FIRST)).isEqualTo(NOW.plusSeconds(70));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证暂时故障先等待再复用原任务，达到三次重试上限后停止。
    void transientFailureWaitsThenReusesJobAndStopsAfterThreeRetries() {
        // 保存 now、固定测试时刻，供后续测试步骤使用。
        LocalDateTime now = NOW;
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for (int retry = 0; retry <= 3; retry++) {
            // 按当前租约规则领取待处理任务。
            var claim = claim("worker", now).getFirst();
            // 断言 claim.retryCount()等于 retry。
            assertThat(claim.retryCount()).isEqualTo(retry);
            // 断言 fail(claim, "worker", ProductIndexFailure.INDEX_UNAVAILABLE, now.plusSeconds(1))为真。
            assertThat(fail(claim, "worker", ProductIndexFailure.INDEX_UNAVAILABLE, now.plusSeconds(1))).isTrue();
            // 当 retry < 3 成立时进入该场景分支。
            if (retry < 3) {
                // 断言 status(FIRST)等于 "RETRY_WAIT"。
                assertThat(status(FIRST)).isEqualTo("RETRY_WAIT");
                // 断言 jobStatus(claim)等于 "RETRY_WAIT"。
                assertThat(jobStatus(claim)).isEqualTo("RETRY_WAIT");
                // 断言 claim("early", now.plusSeconds(29))为空集合或空值。
                assertThat(claim("early", now.plusSeconds(29))).isEmpty();
            // 处理前一条件不成立的请求体、状态或故障路径。
            } else {
                // 断言 status(FIRST)等于 "DEAD"。
                assertThat(status(FIRST)).isEqualTo("DEAD");
                // 断言 jobStatus(claim)等于 "FAILED"。
                assertThat(jobStatus(claim)).isEqualTo("FAILED");
            }
            // 更新now，供当前场景后续步骤读取。
            now = now.plusSeconds(32);
        }
        // 断言 claim("worker", now)为空集合或空值。
        assertThat(claim("worker", now)).isEmpty();
        // 断言 索引任务记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job", Integer.class)).isEqualTo(1);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证模型配额故障直接终止，数据库只记录允许的常量错误码。
    void quotaFailureIsTerminalAndPersistsOnlyAnAllowedConstant() {
        // 按当前租约规则领取待处理任务。
        var claim = claim("worker", NOW).getFirst();
        // 断言 fail(claim, "worker", ProductIndexFailure.MODEL_QUOTA_EXHAUSTED, NOW.plusSeconds(1))为真。
        assertThat(fail(claim, "worker", ProductIndexFailure.MODEL_QUOTA_EXHAUSTED, NOW.plusSeconds(1))).isTrue();
        // 断言 status(FIRST)等于 "DEAD"。
        assertThat(status(FIRST)).isEqualTo("DEAD");
        // 断言 jobStatus(claim)等于 "FAILED"。
        assertThat(jobStatus(claim)).isEqualTo("FAILED");
        // 断言 Outbox 事件的 last_error 查询值等于 "MODEL_QUOTA_EXHAUSTED"。
        assertThat(jdbc.queryForObject("SELECT last_error FROM ops_outbox_event WHERE id = ?",
                // 断言 上一行选定的业务结果等于 "MODEL_QUOTA_EXHAUSTED"。
                String.class, FIRST)).isEqualTo("MODEL_QUOTA_EXHAUSTED");
        // 断言 索引任务的 error_message 查询值等于 1。
        assertThat(jdbc.queryForObject("SELECT error_message FROM ops_index_job WHERE id = ?",
                // 断言 上一行选定的业务结果为空。
                String.class, claim.jobId())).isNull();
        // 断言 claim("worker", NOW.plusDays(1))为空集合或空值。
        assertThat(claim("worker", NOW.plusDays(1))).isEmpty();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证反复崩溃有尝试上限，历史空租约记录仍能被恢复。
    void repeatedCrashesAreBoundedAndLegacyNullLeaseCanBeRecovered() {
        // 更新Outbox 事件的 status = 'PROCESSING'，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_outbox_event SET status = 'PROCESSING' WHERE id = ?", FIRST);
        // 按当前租约规则领取待处理任务。
        var current = claim("worker", NOW).getFirst();
        // 断言 current.retryCount()等于 1。
        assertThat(current.retryCount()).isEqualTo(1);
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for (int retry = 2; retry <= 3; retry++) {
            // 按当前租约规则领取待处理任务。
            current = claim("worker", NOW.plusSeconds(61L * (retry - 1))).getFirst();
            // 断言 current.retryCount()等于 retry。
            assertThat(current.retryCount()).isEqualTo(retry);
        }
        // 断言 claim("worker", NOW.plusSeconds(183))为空集合或空值。
        assertThat(claim("worker", NOW.plusSeconds(183))).isEmpty();
        // 断言 status(FIRST)等于 "DEAD"。
        assertThat(status(FIRST)).isEqualTo("DEAD");
        // 断言 jobStatus(current)等于 "FAILED"。
        assertThat(jobStatus(current)).isEqualTo("FAILED");
        // 断言 Outbox 事件的 last_error 查询值等于 "LEASE_EXPIRED"。
        assertThat(jdbc.queryForObject("SELECT last_error FROM ops_outbox_event WHERE id = ?",
                // 断言 上一行选定的业务结果等于 "LEASE_EXPIRED"。
                String.class, FIRST)).isEqualTo("LEASE_EXPIRED");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 让索引任务插入失败，验证事件领取也回滚。
    void jobInsertFailureRollsBackEventClaim() {
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        jdbc.execute("""
                CREATE TRIGGER fail_product_index_job_insert BEFORE INSERT ON ops_index_job
                FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test failure'
                """);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 验证该故障路径被拒绝，并抛出 RuntimeException。
            assertThatThrownBy(() -> claim("worker", NOW)).isInstanceOf(RuntimeException.class);
            // 断言 status(FIRST)等于 "NEW"。
            assertThat(status(FIRST)).isEqualTo("NEW");
            // 断言 索引任务记录数为零。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job", Integer.class)).isZero();
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally { jdbc.execute("DROP TRIGGER fail_product_index_job_insert"); }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 让任务更新失败，验证心跳和失败状态变更整体回滚。
    void jobUpdateFailureRollsBackHeartbeatAndFailureTransitions() {
        // 按当前租约规则领取待处理任务。
        var claim = claim("worker", NOW).getFirst();
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        jdbc.execute("""
                CREATE TRIGGER fail_product_index_job_update BEFORE UPDATE ON ops_index_job
                FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test failure'
                """);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 验证该故障路径被拒绝，后续继续核对异常类型或错误码。
            assertThatThrownBy(() -> heartbeat(claim, "worker", NOW.plusSeconds(10)))
                    // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                    .isInstanceOf(RuntimeException.class);
            // 断言 Outbox 事件的 lease_until 查询值等于 NOW.plusSeconds(60)。
            assertThat(jdbc.queryForObject("SELECT lease_until FROM ops_outbox_event WHERE id = ?",
                    // 断言 上一行选定的业务结果等于 NOW.plusSeconds(60)。
                    LocalDateTime.class, FIRST)).isEqualTo(NOW.plusSeconds(60));
            // 验证该故障路径被拒绝，后续继续核对异常类型或错误码。
            assertThatThrownBy(() -> fail(claim, "worker", ProductIndexFailure.INDEX_UNAVAILABLE, NOW.plusSeconds(10)))
                    // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                    .isInstanceOf(RuntimeException.class);
            // 断言 status(FIRST)等于 "PROCESSING"。
            assertThat(status(FIRST)).isEqualTo("PROCESSING");
            // 断言 jobStatus(claim)等于 "RUNNING"。
            assertThat(jobStatus(claim)).isEqualTo("RUNNING");
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally { jdbc.execute("DROP TRIGGER fail_product_index_job_update"); }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 并发工作线程跳过已锁行，验证不会领取同一事件。
    void competingWorkersSkipLockedRowsWithoutClaimingTheSameEvent() throws Exception {
        // 更新Outbox 事件的 status = 'NEW'，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_outbox_event SET status = 'NEW' WHERE id = ?", SECOND);
        // 创建并发信号闩以固定测试交错顺序。
        CountDownLatch locked = new CountDownLatch(1);
        // 创建并发信号闩以固定测试交错顺序。
        CountDownLatch release = new CountDownLatch(1);
        // 在可自动关闭的线程池中运行并发操作，限定本次测试的资源生命周期。
        try (var executor = Executors.newFixedThreadPool(2)) {
            // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
            var firstWorker = executor.submit(() -> tx.execute(status -> {
                // 保存 数据库查询得到的业务行，供后续测试步骤使用。
                var rows = repository.claimBatch("worker-a", 1, 3, NOW, NOW.plusSeconds(60));
                // 释放对应信号闩，让等待线程继续处理。
                locked.countDown();
                // 进入需要故障恢复或异常断言保护的测试步骤。
                try {
                    // 按 (!release.await(10, TimeUnit.SECONDS) 条件决定是否处理当前请求或退出等待。
                    if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("test release timeout");
                // 捕获并发等待中断，按测试约定恢复中断标记并退出等待。
                } catch (InterruptedException exception) {
                    // 将同步或资源故障转为明确的测试失败。
                    // 保留或设置当前线程中断标记。
                    // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
                    Thread.currentThread().interrupt(); throw new IllegalStateException(exception);
                }
                // 返回数据库查询得到的业务行，供场景后续操作或断言复用。
                return rows;
            }));
            // 进入需要故障恢复或异常断言保护的测试步骤。
            try {
                // 断言 locked.await(10, TimeUnit.SECONDS)为真。
                assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
                // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
                var second = executor.submit(() -> claim("worker-b", NOW)).get(10, TimeUnit.SECONDS);
                // 断言 second等于 SECOND)。
                assertThat(second).singleElement().satisfies(value -> assertThat(value.outboxId()).isEqualTo(SECOND));
            // 无论断言是否成功，都释放阻塞线程。
            } finally { release.countDown(); }
            // 选取firstWorker.get(10, TimeUnit.SECONDS)作为断言对象，后续检查其值、状态或可见性。
            assertThat(firstWorker.get(10, TimeUnit.SECONDS)).singleElement()
                    // 断言 value.outboxId()等于 FIRST)。
                    .satisfies(value -> assertThat(value.outboxId()).isEqualTo(FIRST));
        }
        // 断言 索引任务记录数等于 2。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job", Integer.class)).isEqualTo(2);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证商品工作线程不消费订单或知识类事件。
    void neverConsumesOrderOrKnowledgeEvents() {
        // 向Outbox 事件写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ops_outbox_event (id, event_id, aggregate_type, aggregate_id,
                  aggregate_version, event_type, payload_json)
                VALUES (88970001, '01KPRODUCTITORDER000000000', 'ORDER', 88010001, 1, 'ORDER_CREATED', '{}'),
                  (88970002, '01KPRODUCTITKNOW0000000000', 'KNOWLEDGE', 88010001, 1, 'KNOWLEDGE_PUBLISHED', '{}')
                """);
        // 断言 claim("worker", NOW)等于 FIRST)。
        assertThat(claim("worker", NOW)).singleElement().satisfies(value -> assertThat(value.outboxId()).isEqualTo(FIRST));
        // 断言 status(88970001)等于 "NEW"。
        assertThat(status(88970001)).isEqualTo("NEW");
        // 断言 status(88970002)等于 "NEW"。
        assertThat(status(88970002)).isEqualTo("NEW");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证确认索引写入时原子完成任务和投影版本，不修改商品业务更新时间。
    void confirmedWriteAtomicallyCompletesJobAndProjectionWithoutChangingBusinessTimestamp() {
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        var claim = claim("worker", LocalDateTime.now(ZoneOffset.UTC)).getFirst();
        // 更新商品的 指定状态字段，构造当前测试需要的状态或故障条件。
        var original = jdbc.queryForObject("SELECT updated_at FROM mall_product WHERE id = 88010001", LocalDateTime.class);
        // 确认已读回的索引版本并推进数据库结果。
        confirm(claim, 2, WriteOutcome.APPLIED);
        // 断言 status(FIRST)等于 "PUBLISHED"。
        assertThat(status(FIRST)).isEqualTo("PUBLISHED");
        // 断言 jobStatus(claim)等于 "SUCCEEDED"。
        assertThat(jobStatus(claim)).isEqualTo("SUCCEEDED");
        // 选取索引任务的 stage 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT stage FROM ops_index_job WHERE id = ?", String.class, claim.jobId()))
                // 断言 上一行选定的业务结果等于 "DONE"。
                .isEqualTo("DONE");
        // 断言 索引任务的 progress_percent 查询值等于 100。
        assertThat(jdbc.queryForObject("SELECT progress_percent FROM ops_index_job WHERE id = ?",
                // 断言 上一行选定的业务结果等于 100。
                Integer.class, claim.jobId())).isEqualTo(100);
        // 断言 searchVersion()等于 2。
        assertThat(searchVersion()).isEqualTo(2);
        // 断言 商品的 version 查询值等于 2。
        assertThat(jdbc.queryForObject("SELECT version FROM mall_product WHERE id = 88010001", Long.class)).isEqualTo(2);
        // 选取商品的 updated_at 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT updated_at FROM mall_product WHERE id = 88010001", LocalDateTime.class))
                // 断言 上一行选定的业务结果等于 original。
                .isEqualTo(original);
        // 验证该故障路径被拒绝，并抛出 IllegalStateException。
        assertThatThrownBy(() -> confirm(claim, 2, WriteOutcome.REPLAYED)).isInstanceOf(IllegalStateException.class);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证迟到事件重放不能降低 MySQL 搜索确认版本。
    void delayedReplayCannotDecreaseConfirmedVersion() {
        // 更新商品的 version = 5, search_version = 5，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE mall_product SET version = 5, search_version = 5 WHERE id = 88010001");
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        var claim = claim("worker", LocalDateTime.now(ZoneOffset.UTC)).getFirst();
        // 确认已读回的索引版本并推进数据库结果。
        confirm(claim, 2, WriteOutcome.REPLAYED);
        // 断言 searchVersion()等于 5。
        assertThat(searchVersion()).isEqualTo(5);
        // 断言 status(FIRST)等于 "PUBLISHED"。
        assertThat(status(FIRST)).isEqualTo("PUBLISHED");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证 ES 中较新文档不能凭空产生目录中不存在的确认版本。
    void newerEsDocumentDoesNotInventItsCatalogConfirmationVersion() {
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        var claim = claim("worker", LocalDateTime.now(ZoneOffset.UTC)).getFirst();
        // 确认已读回的索引版本并推进数据库结果。
        confirm(claim, 2, WriteOutcome.STALE);
        // 断言 searchVersion()为零。
        assertThat(searchVersion()).isZero();
        // 断言 status(FIRST)等于 "PUBLISHED"。
        assertThat(status(FIRST)).isEqualTo("PUBLISHED");
        // 断言 jobStatus(claim)等于 "SUCCEEDED"。
        assertThat(jobStatus(claim)).isEqualTo("SUCCEEDED");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证非法版本和被接管的旧租约不能确认索引结果。
    void impossibleVersionAndReclaimedLeaseCannotConfirm() {
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        // 按当前租约规则领取待处理任务。
        var old = claim("worker", now).getFirst();
        // 验证该故障路径被拒绝，并抛出 IllegalStateException。
        assertThatThrownBy(() -> confirm(old, 9, WriteOutcome.APPLIED)).isInstanceOf(IllegalStateException.class);
        // 断言 status(FIRST)等于 "PROCESSING"。
        assertThat(status(FIRST)).isEqualTo("PROCESSING");
        // 断言 searchVersion()为零。
        assertThat(searchVersion()).isZero();
        // 更新Outbox 事件的 lease_until = ?，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_outbox_event SET lease_until = ? WHERE id = ?", now.minusSeconds(1), FIRST);
        // 更新索引任务的 lease_until = ?，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_index_job SET lease_until = ? WHERE id = ?", now.minusSeconds(1), old.jobId());
        // 按当前租约规则领取待处理任务。
        var current = claim("worker", now).getFirst();
        // 验证该故障路径被拒绝，并抛出 IllegalStateException。
        assertThatThrownBy(() -> confirm(old, 2, WriteOutcome.APPLIED)).isInstanceOf(IllegalStateException.class);
        // 断言 searchVersion()为零。
        assertThat(searchVersion()).isZero();
        // 确认已读回的索引版本并推进数据库结果。
        confirm(current, 2, WriteOutcome.APPLIED);
        // 断言 searchVersion()等于 2。
        assertThat(searchVersion()).isEqualTo(2);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 让任务完成写入失败，验证投影版本与 Outbox 事件一起回滚。
    void jobCompletionFailureRollsBackProjectionAndEventTogether() {
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        var claim = claim("worker", LocalDateTime.now(ZoneOffset.UTC)).getFirst();
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        jdbc.execute("""
                CREATE TRIGGER fail_product_index_job_update BEFORE UPDATE ON ops_index_job
                FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test failure'
                """);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 验证该故障路径被拒绝，并抛出 RuntimeException。
            assertThatThrownBy(() -> confirm(claim, 2, WriteOutcome.APPLIED)).isInstanceOf(RuntimeException.class);
            // 断言 searchVersion()为零。
            assertThat(searchVersion()).isZero();
            // 断言 status(FIRST)等于 "PROCESSING"。
            assertThat(status(FIRST)).isEqualTo("PROCESSING");
            // 断言 jobStatus(claim)等于 "RUNNING"。
            assertThat(jobStatus(claim)).isEqualTo("RUNNING");
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally { jdbc.execute("DROP TRIGGER fail_product_index_job_update"); }
    }

    // 在事务内确认索引结果并推进商品搜索版本。
    // 参数 claim：带所有者、令牌与有效期的任务租约；version：预期业务版本或配置版本；outcome：本场景传入的 WriteOutcome 类型参数。
    private void confirm(ProductOutboxClaim claim, long version, WriteOutcome outcome) {
        // 确认已读回的索引版本并推进数据库结果。
        tx.executeWithoutResult(status -> completion.confirm(claim, "worker", version, outcome));
    }

    // 读取 MySQL 已确认的搜索投影版本。
    private long searchVersion() {
        // 读取商品的实际数据库事实，作为接口返回值之外的核对依据。
        return jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id = 88010001", Long.class);
    }

    // 在真实事务内按给定工作线程和时刻领取商品 Outbox 任务。
    // 参数 worker：租约所有者名称；now：本次操作的固定测试时刻。
    private List<ProductOutboxClaim> claim(String worker, LocalDateTime now) {
        // 返回tx.execute(status -> repository.claimBatch(worker, 10, 3, now, now.plusSeconds(60)))，供场景后续操作或断言复用。
        return tx.execute(status -> repository.claimBatch(worker, 10, 3, now, now.plusSeconds(60)));
    }

    // 续期当前任务租约，核对所有者与令牌约束。
    // 参数 claim：带所有者、令牌与有效期的任务租约；worker：租约所有者名称；now：本次操作的固定测试时刻。
    private boolean heartbeat(ProductOutboxClaim claim, String worker, LocalDateTime now) {
        // 返回Boolean.TRUE.equals(tx.execute(status -> repository.heartbeat(claim, worker, now, now.plusSeco…，供场景后续操作或断言复用。
        return Boolean.TRUE.equals(tx.execute(status -> repository.heartbeat(claim, worker, now, now.plusSeconds(60))));
    }

    // 提交受控的工作失败结果，验证重试或终止策略。
    // 参数 claim：带所有者、令牌与有效期的任务租约；worker：租约所有者名称；failure：预期故障；now：本次操作的固定测试时刻。
    private boolean fail(ProductOutboxClaim claim, String worker, ProductIndexFailure failure, LocalDateTime now) {
        // 返回Boolean.TRUE.equals(tx.execute(status -> repository.fail(claim, worker, failure, now, now.plus…，供场景后续操作或断言复用。
        return Boolean.TRUE.equals(tx.execute(status -> repository.fail(claim, worker, failure, now, now.plusSeconds(30))));
    }

    // 读取或断言业务状态，验证操作的实际流转。
    // 参数 eventId：当前步骤明确指定的业务主键。
    private String status(long eventId) {
        // 读取Outbox 事件的实际数据库事实，作为接口返回值之外的核对依据。
        return jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = ?", String.class, eventId);
    }

    // 读取索引任务状态，核对租约或重试流转。
    // 参数 claim：带所有者、令牌与有效期的任务租约。
    private String jobStatus(ProductOutboxClaim claim) {
        // 读取索引任务的实际数据库事实，作为接口返回值之外的核对依据。
        return jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?", String.class, claim.jobId());
    }
}
