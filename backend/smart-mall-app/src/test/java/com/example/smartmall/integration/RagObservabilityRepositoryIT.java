// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.application.RagTracePersistenceService;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.CitationSnapshot;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.RagTracePersistenceResult;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.RagRetrievalCandidate;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.TraceSnapshot;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.infrastructure.JdbcRagObservabilityRepository;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.Files;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.Path;
// 引入 Java 独立数据库连接和 SQL 故障控制工具。
import java.sql.Connection;
// 引入 Java 独立数据库连接和 SQL 故障控制工具。
import java.sql.DriverManager;
// 引入 Java 独立数据库连接和 SQL 故障控制工具。
import java.sql.Statement;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Clock;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Instant;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.ZoneOffset;
// 引入 Java 测试字节流与本地响应处理工具。
import java.nio.charset.StandardCharsets;
// 引入 Java 合成内容与身份凭证摘要工具。
import java.security.MessageDigest;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.HexFormat;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.List;
// 引入数据库迁移工具，使用项目真实表结构和约束。
import org.flywaydb.core.Flyway;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.BeforeAll;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.Test;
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

// 使用真实 MySQL 验证脱敏轨迹、检索命中和引用的持久化及回滚。
/** MySQL contract tests for redacted trace, retrieval-hit and citation persistence. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证RAG 检索轨迹、命中与引用持久化的集成行为。
class RagObservabilityRepositoryIT {

    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 固定 MySQL 测试镜像版本，保持数据库约束行为可重复。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.36"))
            // 隔离测试数据库名称。
            .withDatabaseName("smart_mall_rag_observability_it")
            // 设置合成数据库用户名。
            .withUsername("smart_mall_test")
            // 设置合成测试口令。
            .withPassword("smart_mall_test_password");

    // 保存 直接核对数据库事实的 JDBC 模板，供本类场景共享。
    private static JdbcTemplate jdbc;
    // 保存 事务边界控制器，供本类场景共享。
    private static TransactionTemplate tx;
    // 保存 被测业务服务，供本类场景共享。
    private static RagTracePersistenceService service;

    // 在本类所有用例前初始化共享依赖。
    @BeforeAll
    // 执行数据库迁移并写入合成业务前置数据。
    static void migrateAndSeed() throws Exception {
        // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        // 创建连接测试 MySQL 的数据源。
        var dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        // 创建直接核对数据库事实的 SQL 模板。
        jdbc = new JdbcTemplate(dataSource);
        // 建立显式 Spring 事务边界。
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        // 从当前工作目录逐级定位后端目录，以加载项目已有合成种子 SQL。
        Path backend = locateBackend();
        // 在测试数据库连接上执行指定项目合成 SQL 文件。
        load(backend.resolve("deploy/seed/catalog-demo.sql"));
        // 在测试数据库连接上执行指定项目合成 SQL 文件。
        load(backend.resolve("deploy/seed/knowledge-demo.sql"));
        // 组合轨迹与引用仓储，以同一事务保存回答的检索成功事实。
        service = new RagTracePersistenceService(new JdbcRagObservabilityRepository(jdbc), new ObjectMapper(),
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                Clock.fixed(Instant.parse("2026-10-17T03:00:00Z"), ZoneOffset.UTC));
        // 向聊天会话写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_chat_session
                    (id, session_no, user_id, title, status, last_message_at, expires_at, version)
                VALUES (88051001, '01KDM0CHAT0000000000000001', 88000001, 'Observability IT', 'ACTIVE',
                        '2026-10-17 03:00:00.000', '2026-11-16 03:00:00.000', 0)
                """);
        // 向聊天消息写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_chat_message
                    (id, message_no, session_id, sequence_no, sender_type, content, content_hash, status, token_count)
                VALUES (88052001, '01KDM0CHAT0000000000000011', 88051001, 0, 'USER',
                        '这款耳机支持多设备切换吗？', UNHEX(SHA2('integration-user-001', 256)), 'COMPLETED', 14),
                       (88052002, '01KDM0CHAT0000000000000012', 88051001, 1, 'ASSISTANT',
                        '演示回复。', UNHEX(SHA2('integration-assistant-002', 256)), 'COMPLETED', 4),
                       (88052003, '01KDM0CHAT0000000000000013', 88051001, 2, 'ASSISTANT',
                        '支持多设备快速切换。', UNHEX(SHA2('integration-assistant-003', 256)), 'COMPLETED', 8),
                       (88052004, '01KDM0CHAT0000000000000014', 88051001, 3, 'ASSISTANT',
                        '回滚验证。', UNHEX(SHA2('integration-assistant-004', 256)), 'COMPLETED', 4)
                """);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证只持久化问题摘要、命中与引用，不保存原始问题和向量。
    void persistsHashHitsAndCitationWithoutRawQueryOrVector() {
        // 写入检索路由、命中数和错误原因等客服观测夹具。
        RagTracePersistenceResult result = tx.execute(status -> service.persist(trace("原始问题不应落库"),
                // 从清理候选页选取符合当前场景的索引候选。
                List.of(candidate()),
                // 构造固定知识版本、片段与摘录的引用快照，验证引用持久化约束。
                List.of(citation())));

        // 断言 result.hitCount()为一。
        assertThat(result.hitCount()).isOne();
        // 断言 result.citationCount()为一。
        assertThat(result.citationCount()).isOne();
        // 断言 ai_trace 表记录数等于 32。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE trace_id = ?", Integer.class,
                // 断言 上一行选定的业务结果为一。
                result.traceId())).isOne();
        // 断言 ai_trace 表的 OCTET_LENGTH(query_hash) 查询值等于 32。
        assertThat(jdbc.queryForObject("SELECT OCTET_LENGTH(query_hash) FROM ai_trace WHERE trace_id = ?", Integer.class,
                // 断言 上一行选定的业务结果等于 32。
                result.traceId())).isEqualTo(32);
        // 断言 检索命中记录数为一。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_retrieval_hit WHERE trace_pk = ?", Integer.class,
                // 断言 上一行选定的业务结果为一。
                result.tracePk())).isOne();
        // 断言 消息引用记录数为一。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE message_id = ?", Integer.class,
                // 断言 上一行选定的业务结果为一。
                88052003L)).isOne();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 让引用写入失败，验证轨迹和检索命中也回滚。
    void rollsBackTraceAndHitsWhenCitationFails() {
        // 保存 traceId 业务标识，供后续测试步骤使用。
        String traceId = "01KDM0TRACE000000000000003";
        // 向消息引用写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_message_citation
                    (id, message_id, ordinal, source_title_snapshot, quote_snapshot)
                VALUES (88055009, 88052004, 1, 'existing citation', 'pre-existing')
                """);
        // 构造消息引用快照，绑定来源版本、片段序号与用户可见摘录。
        CitationSnapshot duplicateOrdinal = new CitationSnapshot(88041001L, 88042002L, 88043001L, 88010001L, 1,
                // 绑定本次调用的参数：1, "智听 Pro 商品知识", 2, "支持多设备快速切换。"；所属方、记录范围和预期值由当前场景明确给定。
                1, "智听 Pro 商品知识", 2, "支持多设备快速切换。");
        // 验证该故障路径被拒绝，并抛出 RuntimeException。
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> service.persist(new TraceSnapshot(traceId,
                // 设置rollback、KNOWLEDGE、COMPLETED等结构化参数或证据字段。
                "rollback", 88051001L, 88000001L, 88052001L, 88052004L, "KNOWLEDGE", "COMPLETED",
                // 绑定本次调用的参数：null, null, null, null；所属方、记录范围和预期值由当前场景明确给定。
                null, null, null, null,
                // 绑定本次调用的参数：1, 1, 0, 1, 0, 1, 1, 2, 1, 1, null；所属方、记录范围和预期值由当前场景明确给定。
                1, 1, 0, 1, 0, 1, 1, 2, 1, 1, null,
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                Instant.parse("2026-10-17T03:00:00Z").atOffset(ZoneOffset.UTC).toLocalDateTime(),
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                Instant.parse("2026-10-17T03:00:00.100Z").atOffset(ZoneOffset.UTC).toLocalDateTime()),
                // 从清理候选页选取符合当前场景的索引候选。
                List.of(candidate()),
                // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                List.of(duplicateOrdinal)))).isInstanceOf(RuntimeException.class);
        // 选取ai_trace 表记录数作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE trace_id = ?", Integer.class, traceId))
                // 断言 上一行选定的业务结果为零。
                .isZero();
        // 断言 检索命中记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_retrieval_hit WHERE trace_pk IN "
                // 断言 上一行选定的业务结果为零。
                + "(SELECT id FROM ai_trace WHERE trace_id = ?)", Integer.class, traceId)).isZero();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证数据库外键拒绝不存在的助手消息。
    void databaseForeignKeyStillRejectsUnknownAssistantMessage() {
        // 构造检索轨迹快照，记录路由、计数、错误及耗时，供原子写入验证。
        TraceSnapshot trace = new TraceSnapshot("01KDM0TRACE000000000000004", "orphan", 88051001L, 88000001L,
                // 绑定本次调用的参数：88052001L, 999999999L, "KNOWLEDGE", "COMPLETED", null, null, null, null, 0, 0, 0；所属方、记录范围和预期值由当前场景明确给定。
                88052001L, 999999999L, "KNOWLEDGE", "COMPLETED", null, null, null, null, 0, 0, 0,
                // 绑定本次调用的参数：0, 0, 0, 0, 0, 0, 0, null；所属方、记录范围和预期值由当前场景明确给定。
                0, 0, 0, 0, 0, 0, 0, null,
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                Instant.parse("2026-10-17T03:00:00Z").atOffset(ZoneOffset.UTC).toLocalDateTime(), null);
        // 验证该故障路径被拒绝，后续继续核对异常类型或错误码。
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> service.persist(trace, List.of(), List.of())))
                // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                .isInstanceOf(RuntimeException.class);
    }

    // 写入检索路由、命中数和错误原因等客服观测夹具。
    // 参数 query：查询筛选参数。
    private static TraceSnapshot trace(String query) {
        // 构造检索轨迹快照，记录路由、计数、错误及耗时，供原子写入验证，并返回该测试对象。
        return new TraceSnapshot("01KDM0TRACE000000000000005", query, 88051001L, 88000001L, 88052001L,
                // 绑定本次调用的参数：88052003L, "KNOWLEDGE", "COMPLETED", null, null, null, "knowledge-v2", 1, 1, 0；所属方、记录范围和预期值由当前场景明确给定。
                88052003L, "KNOWLEDGE", "COMPLETED", null, null, null, "knowledge-v2", 1, 1, 0,
                // 绑定本次调用的参数：42, 0, 180, 260, 482, 44, 28, null；所属方、记录范围和预期值由当前场景明确给定。
                42, 0, 180, 260, 482, 44, 28, null,
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                Instant.parse("2026-10-17T03:00:00Z").atOffset(ZoneOffset.UTC).toLocalDateTime(),
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                Instant.parse("2026-10-17T03:00:00.500Z").atOffset(ZoneOffset.UTC).toLocalDateTime());
    }

    // 构造具有知识来源、片段及内容证据的检索候选，验证命中与引用持久化。
    private static RagRetrievalCandidate candidate() {
        // 保存 content，供后续测试步骤使用。
        String content = "支持多设备快速切换。具体以当前商品知识版本为准。";
        // 构造命中文档的排名、分数、摘要与采用标记，验证命中持久化。
        RetrievalHitSnapshot hit = new RetrievalHitSnapshot("RRF", 1, 88043001L, 88041001L, 88042002L,
                // 计算 SHA-256 摘要，构造固定长度的数据库幂等键。
                88010001L, 0.91, true, 1, sha256(content), "{\"channel\":\"hybrid\"}");
        // 构造带来源、片段和内容证据的检索候选，供引用与回答验证，并返回该测试对象。
        return new RagRetrievalCandidate(hit, content, "智听 Pro 商品知识", 2);
    }

    // 计算 SHA-256 摘要，构造固定长度的数据库幂等键。
    // 参数 content：消息或文档内容。
    private static String sha256(String content) {
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 返回内容的 SHA-256 摘要，用于身份或内容完整性校验。
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    // 对 UTF-8 内容计算摘要，用于内容一致性或幂等键比较。
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
        } catch (java.security.NoSuchAlgorithmException exception) {
            // 当前测试前置条件或等待结果不成立，直接报告断言失败。
            throw new AssertionError(exception);
        }
    }

    // 构造固定知识版本、片段与摘录的引用快照，验证引用持久化约束。
    private static CitationSnapshot citation() {
        // 构造消息引用快照，绑定来源版本、片段序号与用户可见摘录，并返回该测试对象。
        return new CitationSnapshot(88041001L, 88042002L, 88043001L, 88010001L, 1, 1,
                // 补充当前合成请求、断言或证据的文本参数。
                "智听 Pro 商品知识", 2, "支持多设备快速切换。");
    }

    // 从当前工作目录逐级定位后端目录，以加载项目已有合成种子 SQL。
    private static Path locateBackend() {
        // 确定当前场景的验收证据或合成资源文件路径。
        Path working = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        // 解析接口返回的超媒体链接或相对路径。
        Path fromModule = working.resolve("../").normalize();
        // 返回Files.exists(fromModule.resolve("deploy/seed/catalog-demo.sql")) ? fromModule : working，供场景后续操作或断言复用。
        return Files.exists(fromModule.resolve("deploy/seed/catalog-demo.sql")) ? fromModule : working;
    }

    // 在测试数据库连接上执行指定项目合成 SQL 文件。
    // 参数 script：项目合成数据 SQL 文件路径。
    private static void load(Path script) throws Exception {
        // 在独立数据库连接范围内执行操作，结束时自动释放连接。
        try (Connection connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            // 指定项目合成种子 SQL 文件。
            ScriptUtils.executeSqlScript(connection, new org.springframework.core.io.FileSystemResource(script));
        }
    }
}
