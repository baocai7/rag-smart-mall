// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.JdbcProductIndexJobRepository;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.ProductIndexJobQuery;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.ProductIndexJobSummary;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.Path;
// 引入 Java 独立数据库连接和 SQL 故障控制工具。
import java.sql.DriverManager;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.LocalDateTime;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.HexFormat;
// 引入数据库迁移工具，使用项目真实表结构和约束。
import org.flywaydb.core.Flyway;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.AfterAll;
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
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.utility.DockerImageName;

// 用真实 MySQL 验证商品索引任务筛选，以及任务与 Outbox 重试准入的原子性。
/** MySQL contract tests for product index-job filtering and atomic retry admission. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证商品索引任务的持久化与重试原子性的集成行为。
class ProductIndexJobRepositoryIT {

    // 保存 EVENT_ID 业务标识，供本类场景共享。
    private static final long EVENT_ID = 88980001L;
    // 保存 JOB_ID 业务标识，供本类场景共享。
    private static final long JOB_ID = 88980002L;
    // 保存 NULL_OUTBOX_JOB_ID 业务标识，供本类场景共享。
    private static final long NULL_OUTBOX_JOB_ID = 88980003L;
    // 保存 PRODUCT_ID 业务标识，供本类场景共享。
    private static final long PRODUCT_ID = 88010001L;
    // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 13, 12, 0);

    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 固定 MySQL 测试镜像版本，保持数据库约束行为可重复。
            DockerImageName.parse("mysql:8.0.36"))
            // 隔离测试数据库名称。
            .withDatabaseName("smart_mall_product_job_it")
            // 设置合成数据库用户名。
            .withUsername("smart_mall_test")
            // 设置合成测试口令。
            .withPassword("smart_mall_test_password")
            // 设置容器启动参数。
            .withCommand("--log-bin-trust-function-creators=1");

    // 保存 直接核对数据库事实的 JDBC 模板，供本类场景共享。
    private static JdbcTemplate jdbc;
    // 保存 事务边界控制器，供本类场景共享。
    private static TransactionTemplate tx;
    // 保存 被测持久化仓储，供本类场景共享。
    private static JdbcProductIndexJobRepository repository;

    // 在本类所有用例前初始化共享依赖。
    @BeforeAll
    // 执行数据库迁移并写入合成业务前置数据。
    static void migrateAndSeed() throws Exception {
        // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
                .locations("classpath:db/migration").placeholderReplacement(false)
                // 在测试数据库连接上执行指定项目合成 SQL 文件。
                .cleanDisabled(true).load().migrate();
        // 在独立数据库连接范围内执行操作，结束时自动释放连接。
        try (var connection = DriverManager.getConnection(
                // 使用测试容器提供的 JDBC 地址及合成用户名、口令建立隔离数据库连接。
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            // 加载项目已有合成目录种子 SQL。
            ScriptUtils.executeSqlScript(connection,
                    // 确定当前场景的验收证据或合成资源文件路径。
                    new FileSystemResource(Path.of("../deploy/seed/catalog-demo.sql")));
            // 加载项目已有合成目录种子 SQL。
            ScriptUtils.executeSqlScript(connection,
                    // 确定当前场景的验收证据或合成资源文件路径。
                    new FileSystemResource(Path.of("../deploy/seed/knowledge-demo.sql")));
        }
        // 创建连接测试 MySQL 的数据源。
        var dataSource = new DriverManagerDataSource(
                // 使用测试容器提供的 JDBC 地址及合成用户名、口令建立隔离数据库连接。
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        // 创建直接核对数据库事实的 SQL 模板。
        jdbc = new JdbcTemplate(dataSource);
        // 建立显式 Spring 事务边界。
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        // 创建 JdbcProductIndexJobRepository，通过真实 SQL 读取或写入相应业务记录。
        repository = new JdbcProductIndexJobRepository(jdbc);
    }

    // 在每个用例前准备隔离状态。
    @BeforeEach
    // 恢复索引任务与 Outbox 夹具，隔离各个仓储测试。
    void resetFixtures() {
        // 撤销本用例安装的故障触发器，让后续数据库写入恢复正常。
        jdbc.execute("DROP TRIGGER IF EXISTS fail_product_index_job_retry_update");
        // 移除索引任务中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ops_index_job WHERE id IN (?, ?)", JOB_ID, NULL_OUTBOX_JOB_ID);
        // 移除Outbox 事件中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ops_outbox_event WHERE id = ?", EVENT_ID);
        // 向Outbox 事件写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ops_outbox_event
                  (id, event_id, aggregate_type, aggregate_id, aggregate_version, event_type,
                   payload_json, status, retry_count, next_attempt_at)
                VALUES (?, ?, 'PRODUCT', ?, 99, 'PRODUCT_UPSERT', JSON_OBJECT(),
                        'DEAD', 1, ?)
                """, EVENT_ID, "01K80000000000000000000001", PRODUCT_ID, NOW);
        // 向索引任务写入PENDING状态、FAILED状态的合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ops_index_job
                  (id, job_no, idempotency_key, job_type, product_id, outbox_event_id,
                   stage, status, progress_percent, retry_count, max_retry, target_version,
                   error_code, created_at, updated_at)
                VALUES (?, ?, UNHEX(?), 'PRODUCT_UPSERT', ?, ?, 'WRITE_ES', 'FAILED',
                        70, 1, 3, 99, 'INDEX_UNAVAILABLE', ?, ?)
                """, JOB_ID, "PI-PRODUCT-JOB-IT", sha256("product-job-it"), PRODUCT_ID,
                // 绑定本次调用的参数：EVENT_ID, NOW, NOW；所属方、记录范围和预期值由当前场景明确给定。
                EVENT_ID, NOW, NOW);
        // 向索引任务写入PENDING状态的合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ops_index_job
                  (id, job_no, idempotency_key, job_type, product_id, outbox_event_id,
                   stage, status, progress_percent, retry_count, max_retry, target_version,
                   created_at, updated_at)
                VALUES (?, ?, UNHEX(?), 'PRODUCT_UPSERT', ?, NULL, 'PENDING', 'PENDING',
                        0, 0, 3, NULL, ?, ?)
                """, NULL_OUTBOX_JOB_ID, "PI-PRODUCT-JOB-NULL", sha256("product-job-null"),
                // 绑定本次调用的参数：PRODUCT_ID, NOW, NOW；所属方、记录范围和预期值由当前场景明确给定。
                PRODUCT_ID, NOW, NOW);
    }

    // 在本类全部用例后释放共享资源。
    @AfterAll
    // 调用显式附件清理入口并检查其返回。
    static void cleanup() {
        // 当 jdbc != null 成立时进入该场景分支。
        if (jdbc != null) {
            // 移除索引任务中的测试记录，使当前场景从指定数据状态开始。
            jdbc.update("DELETE FROM ops_index_job WHERE id IN (?, ?)", JOB_ID, NULL_OUTBOX_JOB_ID);
            // 移除Outbox 事件中的测试记录，使当前场景从指定数据状态开始。
            jdbc.update("DELETE FROM ops_outbox_event WHERE id = ?", EVENT_ID);
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证仓储只列出商品索引任务，并正确映射可空字段。
    void listsOnlyProductJobsAndMapsNullableFields() {
        // 绑定商品、任务类型、状态、阶段和分页参数，核对仓储筛选范围。
        var page = repository.findPage(new ProductIndexJobQuery(null, null, null, null, 1, 20));

        // 断言 page.total()等于 2。
        assertThat(page.total()).isEqualTo(2);
        // 对page.items()提取指定字段后继续校验，验证当前场景的数据约束。
        assertThat(page.items()).extracting(ProductIndexJobSummary::id)
                // 断言 上一行选定的业务结果恰好按顺序包含 NULL_OUTBOX_JOB_ID, JOB_ID。
                .containsExactly(NULL_OUTBOX_JOB_ID, JOB_ID);
        // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
        var nullable = page.items().stream().filter(job -> job.id() == NULL_OUTBOX_JOB_ID)
                // 从匹配记录中取出目标项；不存在时让测试立即失败。
                .findFirst().orElseThrow();
        // 断言 nullable.outboxEventId()为空。
        assertThat(nullable.outboxEventId()).isNull();
        // 断言 nullable.targetVersion()为空。
        assertThat(nullable.targetVersion()).isNull();
        // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
        var linked = page.items().stream().filter(job -> job.id() == JOB_ID)
                // 从匹配记录中取出目标项；不存在时让测试立即失败。
                .findFirst().orElseThrow();
        // 断言 linked.targetVersion()等于 99L。
        assertThat(linked.targetVersion()).isEqualTo(99L);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证商品、状态和阶段筛选，确保知识任务不进入结果。
    void filtersByProductStatusStageAndExcludesKnowledgeJobs() {
        // 断言 repository.findPage(new ProductIndexJobQuery(等于 1。
        assertThat(repository.findPage(new ProductIndexJobQuery(
                // 断言 上一行选定的业务结果等于 1。
                PRODUCT_ID, "PRODUCT_UPSERT", "FAILED", "WRITE_ES", 1, 20)).total()).isEqualTo(1);
        // 断言 repository.findPage(new ProductIndexJobQuery(等于 1。
        assertThat(repository.findPage(new ProductIndexJobQuery(
                // 断言 上一行选定的业务结果等于 1。
                PRODUCT_ID, null, "PENDING", null, 1, 20)).total()).isEqualTo(1);
        // 向索引任务写入FAILED状态的合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ops_index_job
                  (id, job_no, idempotency_key, job_type, knowledge_version_id,
                   stage, status, progress_percent, retry_count, max_retry, created_at, updated_at)
                VALUES (88980004, 'PI-KNOWLEDGE-JOB-IT', UNHEX(?), 'KNOWLEDGE_INDEX',
                        88042002, 'PARSE', 'FAILED', 20, 1, 3, ?, ?)
                """, sha256("knowledge-job-it"), NOW, NOW);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 断言 repository.findPage(new ProductIndexJobQuery(不泄露或不包含 88980004L。
            assertThat(repository.findPage(new ProductIndexJobQuery(
                    // 绑定本次调用的参数：null, null, null, null, 1, 20)).items(；所属方、记录范围和预期值由当前场景明确给定。
                    null, null, null, null, 1, 20)).items())
                    // 断言 上一行选定的业务结果不泄露或不包含 88980004L。
                    .extracting(ProductIndexJobSummary::id).doesNotContain(88980004L);
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 移除索引任务中的测试记录，使当前场景从指定数据状态开始。
            jdbc.update("DELETE FROM ops_index_job WHERE id = 88980004");
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证重试同时更新索引任务与 Outbox 事件。
    void retryUpdatesJobAndOutboxTogether() {
        // 原子安排索引任务及 Outbox 事件下一次重试。
        boolean updated = tx.execute(status -> repository.scheduleRetry(
                // 绑定本次调用的参数：JOB_ID, 1, NOW.plusSeconds(30；所属方、记录范围和预期值由当前场景明确给定。
                JOB_ID, 1, NOW.plusSeconds(30)));

        // 断言 修改成功的返回对象为真。
        assertThat(updated).isTrue();
        // 断言 索引任务的 status 查询值等于 "RETRY_WAIT"。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?",
                // 断言 上一行选定的业务结果等于 "RETRY_WAIT"。
                String.class, JOB_ID)).isEqualTo("RETRY_WAIT");
        // 断言 索引任务的 retry_count 查询值等于 2。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id = ?",
                // 断言 上一行选定的业务结果等于 2。
                Integer.class, JOB_ID)).isEqualTo(2);
        // 断言 Outbox 事件的 status 查询值等于 "RETRY_WAIT"。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = ?",
                // 断言 上一行选定的业务结果等于 "RETRY_WAIT"。
                String.class, EVENT_ID)).isEqualTo("RETRY_WAIT");
        // 断言 Outbox 事件的 retry_count 查询值等于 2。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_outbox_event WHERE id = ?",
                // 断言 上一行选定的业务结果等于 2。
                Integer.class, EVENT_ID)).isEqualTo(2);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 让 Outbox 条件更新失败，验证索引任务不会单独提交重试状态。
    void failedOutboxCasDoesNotLeaveJobUpdated() {
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        jdbc.execute("""
                CREATE TRIGGER fail_product_index_job_retry_update
                BEFORE UPDATE ON ops_outbox_event
                FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test retry failure'
                """);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 验证该故障路径被拒绝，并抛出 RuntimeException。
            assertThatThrownBy(() -> tx.executeWithoutResult(status ->
                    // 原子安排索引任务及 Outbox 事件下一次重试。
                    repository.scheduleRetry(JOB_ID, 1, NOW.plusSeconds(30))))
                    // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                    .isInstanceOf(RuntimeException.class);
            // 断言 索引任务的 status 查询值等于 "FAILED"。
            assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id = ?",
                    // 断言 上一行选定的业务结果等于 "FAILED"。
                    String.class, JOB_ID)).isEqualTo("FAILED");
            // 断言 索引任务的 retry_count 查询值等于 1。
            assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id = ?",
                    // 断言 上一行选定的业务结果等于 1。
                    Integer.class, JOB_ID)).isEqualTo(1);
            // 断言 Outbox 事件的 status 查询值等于 "DEAD"。
            assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = ?",
                    // 断言 上一行选定的业务结果等于 "DEAD"。
                    String.class, EVENT_ID)).isEqualTo("DEAD");
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 撤销本用例安装的故障触发器，让后续数据库写入恢复正常。
            jdbc.execute("DROP TRIGGER IF EXISTS fail_product_index_job_retry_update");
        }
    }

    // 计算 SHA-256 摘要，构造固定长度的数据库幂等键。
    // 参数 value：本次设置或核对的目标值。
    private static String sha256(String value) {
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 返回内容的 SHA-256 摘要，用于身份或内容完整性校验。
            return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    // 对 UTF-8 内容计算摘要，用于内容一致性或幂等键比较。
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
        } catch (java.security.NoSuchAlgorithmException exception) {
            // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
            throw new IllegalStateException("SHA-256 is required", exception);
        }
    }
}
