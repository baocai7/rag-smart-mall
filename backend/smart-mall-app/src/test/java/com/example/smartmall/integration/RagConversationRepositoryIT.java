// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.ChatMessageStatus;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.ChatSenderType;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.RagFeedbackReason;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.infrastructure.JdbcRagConversationRepository;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.ApiException;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Java 测试字节流与本地响应处理工具。
import java.nio.charset.StandardCharsets;
// 引入 Java 合成内容与身份凭证摘要工具。
import java.security.MessageDigest;
// 引入 Java 独立数据库连接和 SQL 故障控制工具。
import java.sql.DriverManager;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.LocalDateTime;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.HexFormat;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.List;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.Callable;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.ExecutorService;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.Executors;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.Future;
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
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.jdbc.datasource.DriverManagerDataSource;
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

// 用 MySQL 验证所属方隔离、过期、JSON 元数据约束及加锁分配消息序号。
/** MySQL contract tests for owner isolation, expiry, JSON metadata and locked message sequencing. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证RAG 会话、消息及反馈持久化的集成行为。
class RagConversationRepositoryIT {

    // 保存 SESSION_ID 业务标识，供本类场景共享。
    private static final long SESSION_ID = 88050001L;
    // 保存 SESSION_NO，供本类场景共享。
    private static final String SESSION_NO = "01K80000000000000000000011";
    // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 14, 12, 0);
    // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
    private static final byte[] OWNER_HASH = digest("rag-owner-it");
    // 保存 CLAIM_USER_ID 业务标识，供本类场景共享。
    private static final long CLAIM_USER_ID = 88050002L;
    // 保存 CLAIM_TRACE_ID 业务标识，供本类场景共享。
    private static final String CLAIM_TRACE_ID = "01K80000000000000000000013";
    // 保存 FEEDBACK_USER_ID 业务标识，供本类场景共享。
    private static final long FEEDBACK_USER_ID = 88050101L;
    // 保存 FEEDBACK_SESSION_ID 业务标识，供本类场景共享。
    private static final long FEEDBACK_SESSION_ID = 88050102L;
    // 保存 FEEDBACK_SESSION_NO，供本类场景共享。
    private static final String FEEDBACK_SESSION_NO = "01K80000000000000000000041";
    // 保存 FEEDBACK_ASSISTANT_MESSAGE_ID 业务标识，供本类场景共享。
    private static final long FEEDBACK_ASSISTANT_MESSAGE_ID = 88050103L;
    // 保存 FEEDBACK_ASSISTANT_MESSAGE_NO，供本类场景共享。
    private static final String FEEDBACK_ASSISTANT_MESSAGE_NO = "01K80000000000000000000042";
    // 保存 FEEDBACK_USER_MESSAGE_ID 业务标识，供本类场景共享。
    private static final long FEEDBACK_USER_MESSAGE_ID = 88050104L;
    // 保存 FEEDBACK_USER_MESSAGE_NO，供本类场景共享。
    private static final String FEEDBACK_USER_MESSAGE_NO = "01K80000000000000000000043";
    // 保存 HISTORY_USER_ID 业务标识，供本类场景共享。
    private static final long HISTORY_USER_ID = 88050201L;
    // 保存 HISTORY_SESSION_ID 业务标识，供本类场景共享。
    private static final long HISTORY_SESSION_ID = 88050202L;
    // 保存 HISTORY_SESSION_NO，供本类场景共享。
    private static final String HISTORY_SESSION_NO = "01K80000000000000000000051";
    // 保存 HISTORY_USER_MESSAGE_ID 业务标识，供本类场景共享。
    private static final long HISTORY_USER_MESSAGE_ID = 88050203L;
    // 保存 HISTORY_USER_MESSAGE_NO，供本类场景共享。
    private static final String HISTORY_USER_MESSAGE_NO = "01K80000000000000000000052";
    // 保存 HISTORY_ASSISTANT_MESSAGE_ID 业务标识，供本类场景共享。
    private static final long HISTORY_ASSISTANT_MESSAGE_ID = 88050204L;
    // 保存 HISTORY_ASSISTANT_MESSAGE_NO，供本类场景共享。
    private static final String HISTORY_ASSISTANT_MESSAGE_NO = "01K80000000000000000000053";
    // 保存 HISTORY_TRACE_ID 业务标识，供本类场景共享。
    private static final String HISTORY_TRACE_ID = "01K80000000000000000000054";

    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 固定 MySQL 测试镜像版本，保持数据库约束行为可重复。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.36"))
            // 隔离测试数据库名称。
            .withDatabaseName("smart_mall_rag_conversation_it")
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
    private static JdbcRagConversationRepository repository;

    // 在本类所有用例前初始化共享依赖。
    @BeforeAll
    // 执行项目数据库迁移，创建仓储测试所需的实际表结构。
    static void migrate() {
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
        // 创建 JdbcRagConversationRepository，通过真实 SQL 读取或写入相应业务记录。
        repository = new JdbcRagConversationRepository(jdbc,new com.example.smartmall.rag.infrastructure.GuidePlanSnapshotReader());
    }

    // 在每个用例前准备隔离状态。
    @BeforeEach
    // 重置当前用例的数据库、故障开关或服务状态。
    void reset() {
        // 移除操作审计中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM sys_audit_log WHERE target_type = 'AI_CHAT_SESSION' AND target_id = ?", SESSION_NO);
        // 移除聊天消息中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ai_chat_message WHERE session_id = ?", SESSION_ID);
        // 移除聊天会话中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ai_chat_session WHERE id = ?", SESSION_ID);
        // 移除用户账户中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM sys_user WHERE id = ?", CLAIM_USER_ID);
        // 向聊天会话写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_chat_session
                    (id, session_no, user_id, guest_key_hash, title, status, last_message_at, expires_at, version,
                     created_at, updated_at)
                VALUES (?, ?, NULL, ?, 'Integration session', 'ACTIVE', ?, ?, 0, ?, ?)
                """, SESSION_ID, SESSION_NO, OWNER_HASH, NOW, NOW.plusDays(30), NOW, NOW);
    }

    // 在本类全部用例后释放共享资源。
    @AfterAll
    // 调用显式附件清理入口并检查其返回。
    static void cleanup() {
        // 当 jdbc != null 成立时进入该场景分支。
        if (jdbc != null) {
            // 移除聊天消息中的测试记录，使当前场景从指定数据状态开始。
            jdbc.update("DELETE FROM ai_chat_message WHERE session_id = ?", SESSION_ID);
            // 移除聊天会话中的测试记录，使当前场景从指定数据状态开始。
            jdbc.update("DELETE FROM ai_chat_session WHERE id = ?", SESSION_ID);
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证只读取匹配所属方的会话，并排除过期会话。
    void readsOnlyMatchingOwnerAndRejectsExpiredSession() {
        // 构造用户或游客的会话所属方。
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        // 选取repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW)作为断言对象，后续检查其值、状态或可见性。
        assertThat(repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW)).isPresent();
        // 选取repository.findOwnedActiveSessionForUpdate(SESSION_NO, owner, NOW)作为断言对象，后续检查其值、状态或可见性。
        assertThat(repository.findOwnedActiveSessionForUpdate(SESSION_NO, owner, NOW)).isPresent();
        // 断言 repository.findOwnedActiveSessionForUpdate("01K80000000000000000000099", owner, NOW)为空集合或空值。
        assertThat(repository.findOwnedActiveSessionForUpdate("01K80000000000000000000099", owner, NOW)).isEmpty();
        // 断言 repository.findOwnedActiveSessionForUpdate(SESSION_ID,恰好按顺序包含 SESSION_NO。
        assertThat(repository.findOwnedActiveSessionForUpdate(SESSION_ID,
                // 构造用户或游客的会话所属方。
                new ConversationOwner(null, digest("wrong-owner")), NOW)).isEmpty();
        // 断言 repository.findOwnedActiveSessionForUpdate(SESSION_NO,恰好按顺序包含 SESSION_NO。
        assertThat(repository.findOwnedActiveSessionForUpdate(SESSION_NO,
                // 构造用户或游客的会话所属方。
                new ConversationOwner(null, digest("wrong-owner")), NOW)).isEmpty();
        // 断言 repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW.plusDays(31))为空集合或空值。
        assertThat(repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW.plusDays(31))).isEmpty();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证会话列表和软删除都限定在当前所属方。
    void listsAndSoftDeletesOnlyTheOwnedSession() {
        // 构造用户或游客的会话所属方。
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        // 选取repository.findOwnedActiveSessions(owner, 10)作为断言对象，后续检查其值、状态或可见性。
        assertThat(repository.findOwnedActiveSessions(owner, 10))
                // 对上一行选定的业务结果提取指定字段后继续校验，验证当前场景的数据约束。
                .extracting(session -> session.sessionNo())
                // 断言 上一行选定的业务结果恰好按顺序包含 SESSION_NO。
                .containsExactly(SESSION_NO);

        // 断言 repository.softDeleteOwnedSession(SESSION_NO, owner, NOW)为真。
        assertThat(repository.softDeleteOwnedSession(SESSION_NO, owner, NOW)).isTrue();
        // 断言 repository.findOwnedActiveSessions(owner, 10)为空集合或空值。
        assertThat(repository.findOwnedActiveSessions(owner, 10)).isEmpty();
        // 断言 repository.softDeleteOwnedSession(SESSION_NO,等于 "DELETED"。
        assertThat(repository.softDeleteOwnedSession(SESSION_NO,
                // 构造用户或游客的会话所属方。
                new ConversationOwner(null, digest("wrong-owner")), NOW)).isFalse();
        // 断言 聊天会话的 status 查询值等于 "DELETED"。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_chat_session WHERE id = ?", String.class,
                // 断言 上一行选定的业务结果等于 "DELETED"。
                SESSION_ID)).isEqualTo("DELETED");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证有效游客会话认领、所属方迁移和审计写入原子提交。
    void claimsActiveGuestSessionForUserAndWritesAuditAtomically() {
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, 'fixture-hash', 'Claim User', 'ACTIVE')
                """, CLAIM_USER_ID, "rag-claim-" + CLAIM_USER_ID);
        // 构造用户或游客的会话所属方。
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        // 断言 repository.claimGuestSession(等于 CLAIM_USER_ID。
        tx.executeWithoutResult(status -> assertThat(repository.claimGuestSession(
                // 断言 上一行选定的业务结果为真。
                SESSION_NO, owner, CLAIM_USER_ID, CLAIM_TRACE_ID, NOW)).isTrue());

        // 选取聊天会话的 user_id 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT user_id FROM ai_chat_session WHERE id = ?", Long.class, SESSION_ID))
                // 断言 上一行选定的业务结果等于 CLAIM_USER_ID。
                .isEqualTo(CLAIM_USER_ID);
        // 断言 聊天会话的 guest_key_hash 查询值等于 1。
        assertThat(jdbc.queryForObject("SELECT guest_key_hash FROM ai_chat_session WHERE id = ?", byte[].class,
                // 断言 上一行选定的业务结果为空。
                SESSION_ID)).isNull();
        // 选取聊天会话的 version 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT version FROM ai_chat_session WHERE id = ?", Integer.class, SESSION_ID))
                // 断言 上一行选定的业务结果等于 1。
                .isEqualTo(1);
        // 断言 操作审计记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE trace_id = ?", Integer.class,
                // 断言 上一行选定的业务结果等于 1。
                CLAIM_TRACE_ID)).isEqualTo(1);
        // 断言 repository.claimGuestSession(SESSION_NO, owner, CLAIM_USER_ID, CLAIM_TRACE_ID, NOW)为假。
        assertThat(repository.claimGuestSession(SESSION_NO, owner, CLAIM_USER_ID, CLAIM_TRACE_ID, NOW)).isFalse();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证消息元数据与内容摘要持久化，并同步推进会话版本。
    void persistsMetadataHashAndUpdatesSessionVersion() {
        // 构造用户或游客的会话所属方。
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        // 为当前测试依赖提供回调，在实际调用时按本场景设定处理参数和结果。
        tx.executeWithoutResult(status -> {
            // 保存 会话记录，供后续测试步骤使用。
            var session = repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW).orElseThrow();
            // 向会话追加具有确定状态和内容摘要的消息。
            repository.appendMessage(SESSION_ID + 1, "01K80000000000000000000012", session, ChatSenderType.USER,
                    // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
                    null, "hello", digest("hello"), ChatMessageStatus.COMPLETED, null, 4,
                    // 补充当前合成请求、断言或证据的文本参数。
                    "{\"mode\":\"test\"}", NOW);
        });
        // 断言 聊天消息的 sequence_no 查询值等于 "test"。
        assertThat(jdbc.queryForObject("SELECT sequence_no FROM ai_chat_message WHERE id = ?", Integer.class,
                // 断言 上一行选定的业务结果为零。
                SESSION_ID + 1)).isZero();
        // 断言 jdbc.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(metadata_json, '$.mode')) "等于 "test"。
        assertThat(jdbc.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(metadata_json, '$.mode')) "
                // 断言 上一行选定的业务结果等于 "test"。
                + "FROM ai_chat_message WHERE id = ?", String.class, SESSION_ID + 1)).isEqualTo("test");
        // 选取聊天会话的 version 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT version FROM ai_chat_session WHERE id = ?", Integer.class, SESSION_ID))
                // 断言 上一行选定的业务结果等于 1。
                .isEqualTo(1);
        // 断言 聊天会话的 last_message_at 查询值等于 NOW。
        assertThat(jdbc.queryForObject("SELECT last_message_at FROM ai_chat_session WHERE id = ?", LocalDateTime.class,
                // 断言 上一行选定的业务结果等于 NOW。
                SESSION_ID)).isEqualTo(NOW);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证助手消息只有在预期状态匹配时才能推进状态。
    void transitionsAssistantMessageOnlyFromExpectedState() {
        // 构造用户或游客的会话所属方。
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        // 为当前测试依赖提供回调，在实际调用时按本场景设定处理参数和结果。
        tx.executeWithoutResult(status -> {
            // 保存 会话记录，供后续测试步骤使用。
            var session = repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW).orElseThrow();
            // 向会话追加具有确定状态和内容摘要的消息。
            repository.appendMessage(SESSION_ID + 4, "01K80000000000000000000024", session,
                    // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
                    ChatSenderType.ASSISTANT, null, "", digest(""), ChatMessageStatus.PENDING,
                    // 补充当前合成请求、断言或证据的文本参数。
                    "01K80000000000000000000025", 0, null, NOW);
        });

        // 断言 repository.transitionMessage("01K80000000000000000000024", ChatMessageStatus.PENDING,等于 "STREAMING"。
        assertThat(repository.transitionMessage("01K80000000000000000000024", ChatMessageStatus.PENDING,
                // 断言 上一行选定的业务结果为真。
                ChatMessageStatus.STREAMING, "", digest(""), 0, null, NOW)).isTrue();
        // 断言 repository.transitionMessage("01K80000000000000000000024", ChatMessageStatus.PENDING,等于 "STREAMING"。
        assertThat(repository.transitionMessage("01K80000000000000000000024", ChatMessageStatus.PENDING,
                // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
                ChatMessageStatus.FAILED, "late", digest("late"), 0,
                // 补充当前合成请求、断言或证据的文本参数。
                "{\"code\":\"late\"}", NOW)).isFalse();
        // 断言 聊天消息的 status 查询值等于 "STREAMING"。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_chat_message WHERE id = ?", String.class,
                // 断言 上一行选定的业务结果等于 "STREAMING"。
                SESSION_ID + 4)).isEqualTo("STREAMING");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证仅有界恢复过旧的非终态助手消息。
    void recoversOnlyStaleNonterminalAssistantMessagesInBoundedBatches() {
        // 保存 当前所属方的消息结果列表，供后续测试步骤使用。
        Object[][] messages = {
                // 给出消息主键、序号、发送方、状态与时间的对照夹具，区分可恢复与不可恢复记录。
                { 88050031L, "01K80000000000000000000031", 0, "ASSISTANT", "PENDING", NOW.minusMinutes(2) },
                // 给出消息主键、序号、发送方、状态与时间的对照夹具，区分可恢复与不可恢复记录。
                { 88050032L, "01K80000000000000000000032", 1, "ASSISTANT", "STREAMING", NOW.minusMinutes(2) },
                // 给出消息主键、序号、发送方、状态与时间的对照夹具，区分可恢复与不可恢复记录。
                { 88050033L, "01K80000000000000000000033", 2, "ASSISTANT", "PENDING", NOW },
                // 给出消息主键、序号、发送方、状态与时间的对照夹具，区分可恢复与不可恢复记录。
                { 88050034L, "01K80000000000000000000034", 3, "USER", "PENDING", NOW.minusMinutes(2) },
                // 给出消息主键、序号、发送方、状态与时间的对照夹具，区分可恢复与不可恢复记录。
                { 88050035L, "01K80000000000000000000035", 4, "ASSISTANT", "COMPLETED", NOW.minusMinutes(2) }
        };
        // 逐个处理 当前所属方的消息结果列表，验证每条记录或等待每个并发结果。
        for (Object[] message : messages) {
            // 向聊天消息写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("""
                    INSERT INTO ai_chat_message
                        (id, message_no, session_id, sequence_no, sender_type, content, content_hash,
                         status, trace_id, token_count, created_at)
                    VALUES (?, ?, ?, ?, ?, '', ?, ?, NULL, 0, ?)
                    """, message[0], message[1], SESSION_ID, message[2], message[3], digest(""), message[4], message[5]);
        }

        // 断言 repository.failStaleAssistantMessages(NOW.minusMinutes(1), 1, "recovered",等于 1。
        assertThat(repository.failStaleAssistantMessages(NOW.minusMinutes(1), 1, "recovered",
                // 断言 上一行选定的业务结果等于 1。
                digest("recovered"), "{\"code\":\"RAG_STREAM_RECOVERY_TIMEOUT\"}")).isEqualTo(1);
        // 断言 repository.failStaleAssistantMessages(NOW.minusMinutes(1), 10, "recovered",等于 1。
        assertThat(repository.failStaleAssistantMessages(NOW.minusMinutes(1), 10, "recovered",
                // 断言 上一行选定的业务结果等于 1。
                digest("recovered"), "{\"code\":\"RAG_STREAM_RECOVERY_TIMEOUT\"}")).isEqualTo(1);
        // 断言 repository.failStaleAssistantMessages(NOW.minusMinutes(1), 10, "recovered",含有键值 "status", "FAILED"。
        assertThat(repository.failStaleAssistantMessages(NOW.minusMinutes(1), 10, "recovered",
                // 断言 上一行选定的业务结果为零。
                digest("recovered"), "{\"code\":\"RAG_STREAM_RECOVERY_TIMEOUT\"}")).isZero();

        // 断言 jdbc.queryForList("""含有键值 "status", "FAILED"。
        assertThat(jdbc.queryForList("""
                SELECT message_no, status, content,
                       JSON_UNQUOTE(JSON_EXTRACT(metadata_json, '$.code')) AS failure_code
                  FROM ai_chat_message WHERE session_id = ? ORDER BY sequence_no
                """, SESSION_ID)).satisfiesExactly(
                        // 断言 数据库结果记录含有键值 "status", "FAILED"。
                        row -> assertThat(row).containsEntry("status", "FAILED")
                                // 断言 上一行选定的业务结果含有键值 "content", "recovered"。
                                .containsEntry("content", "recovered")
                                // 断言 上一行选定的业务结果含有键值 "failure_code", "RAG_STREAM_RECOVERY_TIMEOUT"),。
                                .containsEntry("failure_code", "RAG_STREAM_RECOVERY_TIMEOUT"),
                        // 断言 数据库结果记录含有键值 "status", "FAILED"。
                        row -> assertThat(row).containsEntry("status", "FAILED")
                                // 断言 上一行选定的业务结果含有键值 "content", "recovered"。
                                .containsEntry("content", "recovered")
                                // 断言 上一行选定的业务结果含有键值 "failure_code", "RAG_STREAM_RECOVERY_TIMEOUT"),。
                                .containsEntry("failure_code", "RAG_STREAM_RECOVERY_TIMEOUT"),
                        // 断言 数据库结果记录含有键值 "status", "PENDING"。
                        row -> assertThat(row).containsEntry("status", "PENDING").containsEntry("content", ""),
                        // 断言 数据库结果记录含有键值 "status", "PENDING"。
                        row -> assertThat(row).containsEntry("status", "PENDING").containsEntry("content", ""),
                        // 断言 数据库结果记录含有键值 "status", "COMPLETED"。
                        row -> assertThat(row).containsEntry("status", "COMPLETED").containsEntry("content", ""));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 并发追加消息，验证消息序号唯一且有序。
    void concurrentAppendsReceiveUniqueOrderedSequences() throws Exception {
        // 构造用户或游客的会话所属方。
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        // 创建场景所需线程池，支持受控并发或心跳调度。
        ExecutorService executor = Executors.newFixedThreadPool(2);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 保存 清理任务查询与状态服务，供后续测试步骤使用。
            List<Callable<Integer>> tasks = List.of(
                    // 在独立事务内向会话追加消息，返回数据库分配的序号。
                    () -> appendInTransaction(owner, 88050011L, "01K80000000000000000000021", "one"),
                    // 在独立事务内向会话追加消息，返回数据库分配的序号。
                    () -> appendInTransaction(owner, 88050012L, "01K80000000000000000000022", "two"));
            // 保存 results，供后续测试步骤使用。
            List<Future<Integer>> results = executor.invokeAll(tasks);
            // 断言 results恰好包含 0, 1。
            assertThat(results).extracting(this::getUnchecked).containsExactlyInAnyOrder(0, 1);
            // 断言 聊天消息的 sequence_no 查询值恰好按顺序包含 0, 1。
            assertThat(jdbc.queryForList("SELECT sequence_no FROM ai_chat_message WHERE session_id = ? "
                    // 断言 上一行选定的业务结果恰好按顺序包含 0, 1。
                    + "ORDER BY sequence_no", Integer.class, SESSION_ID)).containsExactly(0, 1);
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 请求中断测试线程池任务并关闭执行器。
            executor.shutdownNow();
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证数据库 JSON 约束直接拒绝非法内容。
    void rejectsInvalidJsonAtMySqlBoundary() {
        // 构造用户或游客的会话所属方。
        ConversationOwner owner = new ConversationOwner(null, OWNER_HASH);
        // 验证该故障路径被拒绝，并抛出 RuntimeException。
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            // 保存 会话记录，供后续测试步骤使用。
            var session = repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW).orElseThrow();
            // 向会话追加具有确定状态和内容摘要的消息。
            repository.appendMessage(SESSION_ID + 3, "01K80000000000000000000023", session, ChatSenderType.USER,
                    // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
                    null, "bad", digest("bad"), ChatMessageStatus.COMPLETED, null, 0, "not-json", NOW);
        // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
        })).isInstanceOf(RuntimeException.class);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证只有所属方的已完成助手消息可反馈，重复反馈更新原记录。
    void persistsFeedbackOnlyForOwnedCompletedAssistantAndUpdatesDuplicate() {
        // 准备反馈所需的会话、助手与用户消息，覆盖状态和所有权边界。
        resetFeedbackFixture();
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 构造用户或游客的会话所属方。
            ConversationOwner owner = new ConversationOwner(FEEDBACK_USER_ID, null);

            // 按消息所属方写入或更新反馈。
            var first = repository.saveOwnedFeedback(FEEDBACK_ASSISTANT_MESSAGE_NO, owner, 1,
                    // 绑定反馈评分、原因、说明与写入时刻，验证同一所属方更新原反馈。
                    RagFeedbackReason.NOT_RELEVANT, "too broad", NOW);
            // 从业务返回数据中提取标识。
            long feedbackId = first.id();
            // 断言 first.messageNo()等于 FEEDBACK_ASSISTANT_MESSAGE_NO。
            assertThat(first.messageNo()).isEqualTo(FEEDBACK_ASSISTANT_MESSAGE_NO);
            // 断言 first.rating()等于 1。
            assertThat(first.rating()).isEqualTo(1);
            // 断言 first.reason()等于 RagFeedbackReason.NOT_RELEVANT。
            assertThat(first.reason()).isEqualTo(RagFeedbackReason.NOT_RELEVANT);

            // 按消息所属方写入或更新反馈。
            var updated = repository.saveOwnedFeedback(FEEDBACK_ASSISTANT_MESSAGE_NO, owner, -1,
                    // 绑定反馈评分、原因、说明与写入时刻，验证同一所属方更新原反馈。
                    RagFeedbackReason.TOOL_ERROR, null, NOW.plusMinutes(1));
            // 断言 updated.id()等于 feedbackId。
            assertThat(updated.id()).isEqualTo(feedbackId);
            // 断言 updated.rating()等于 -1。
            assertThat(updated.rating()).isEqualTo(-1);
            // 断言 updated.reason()等于 RagFeedbackReason.TOOL_ERROR。
            assertThat(updated.reason()).isEqualTo(RagFeedbackReason.TOOL_ERROR);
            // 断言 消息反馈记录数等于 1。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_feedback WHERE message_id = ?",
                    // 断言 上一行选定的业务结果等于 1。
                    Integer.class, FEEDBACK_ASSISTANT_MESSAGE_ID)).isEqualTo(1);

            // 验证该故障路径被拒绝，并抛出 ApiException。
            assertThatThrownBy(() -> repository.saveOwnedFeedback(FEEDBACK_USER_MESSAGE_NO, owner, 1,
                    // 绑定本次调用的参数：null, null, NOW；所属方、记录范围和预期值由当前场景明确给定。
                    null, null, NOW))
                    // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                    .isInstanceOf(ApiException.class)
                    // 对上一行选定的业务结果提取指定字段后继续校验，验证当前场景的数据约束。
                    .extracting(error -> ((ApiException) error).errorCode())
                    // 断言 上一行选定的业务结果等于 ErrorCode.RESOURCE_NOT_FOUND。
                    .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
            // 验证该故障路径被拒绝，并抛出 ApiException。
            assertThatThrownBy(() -> repository.saveOwnedFeedback(FEEDBACK_ASSISTANT_MESSAGE_NO,
                    // 构造用户或游客的会话所属方。
                    new ConversationOwner(88050105L, null), 1, null, null, NOW))
                    // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                    .isInstanceOf(ApiException.class)
                    // 对上一行选定的业务结果提取指定字段后继续校验，验证当前场景的数据约束。
                    .extracting(error -> ((ApiException) error).errorCode())
                    // 断言 上一行选定的业务结果等于 ErrorCode.RESOURCE_NOT_FOUND。
                    .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 移除当前反馈测试创建的数据，使其他用例不受关联记录影响。
            cleanupFeedbackFixture();
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证所属方消息列表带引用，并正确提供下一页探测。
    void readsOwnedMessagesWithCitationsAndLookahead() {
        // 准备消息历史、引用和所属方夹具，覆盖分页与可见性。
        resetHistoryFixture();
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 构造用户或游客的会话所属方。
            ConversationOwner owner = new ConversationOwner(HISTORY_USER_ID, null);
            // 保存 当前所属方的消息结果列表，供后续测试步骤使用。
            var messages = repository.findOwnedMessages(HISTORY_SESSION_NO, owner, 2, NOW);
            // 断言 当前所属方的消息结果列表的数量为 2。
            assertThat(messages).hasSize(2);
            // 断言 messages.get(0).messageNo()等于 HISTORY_USER_MESSAGE_NO。
            assertThat(messages.get(0).messageNo()).isEqualTo(HISTORY_USER_MESSAGE_NO);
            // 断言 messages.get(1).messageNo()等于 HISTORY_ASSISTANT_MESSAGE_NO。
            assertThat(messages.get(1).messageNo()).isEqualTo(HISTORY_ASSISTANT_MESSAGE_NO);
            // 对messages.get(1).citations()继续检查结果的业务约束，验证当前场景的数据约束。
            assertThat(messages.get(1).citations()).singleElement().satisfies(citation -> {
                // 断言 citation.sourceTitle()等于 "Returns policy"。
                assertThat(citation.sourceTitle()).isEqualTo("Returns policy");
                // 断言 citation.quote()等于 "Seven days"。
                assertThat(citation.quote()).isEqualTo("Seven days");
            });
            // 选取repository.findOwnedAssistantStream(HISTORY_TRACE_ID, owner, NOW)作为断言对象，后续检查其值、状态或可见性。
            assertThat(repository.findOwnedAssistantStream(HISTORY_TRACE_ID, owner, NOW)).get()
                    // 对上一行选定的业务结果继续检查结果的业务约束，验证当前场景的数据约束。
                    .satisfies(stream -> {
                        // 断言 stream.traceId()等于 HISTORY_TRACE_ID。
                        assertThat(stream.traceId()).isEqualTo(HISTORY_TRACE_ID);
                        // 断言 stream.sessionNo()等于 HISTORY_SESSION_NO。
                        assertThat(stream.sessionNo()).isEqualTo(HISTORY_SESSION_NO);
                        // 断言 stream.messageNo()等于 HISTORY_ASSISTANT_MESSAGE_NO。
                        assertThat(stream.messageNo()).isEqualTo(HISTORY_ASSISTANT_MESSAGE_NO);
                        // 断言 stream.status()等于 ChatMessageStatus.COMPLETED。
                        assertThat(stream.status()).isEqualTo(ChatMessageStatus.COMPLETED);
                    });
            // 断言 repository.findOwnedAssistantStream(HISTORY_TRACE_ID,为空集合或空值。
            assertThat(repository.findOwnedAssistantStream(HISTORY_TRACE_ID,
                    // 构造用户或游客的会话所属方。
                    new ConversationOwner(88050205L, null), NOW)).isEmpty();
            // 断言 repository.findOwnedMessages(HISTORY_SESSION_NO,为空集合或空值。
            assertThat(repository.findOwnedMessages(HISTORY_SESSION_NO,
                    // 构造用户或游客的会话所属方。
                    new ConversationOwner(88050205L, null), 10, NOW)).isEmpty();
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 移除当前会话历史与引用夹具，隔离后续用例。
            cleanupHistoryFixture();
        }
    }

    // 准备反馈所需的会话、助手与用户消息，覆盖状态和所有权边界。
    private void resetFeedbackFixture() {
        // 移除当前反馈测试创建的数据，使其他用例不受关联记录影响。
        cleanupFeedbackFixture();
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, 'test-password-hash', 'Feedback User', 'ACTIVE')
                """, FEEDBACK_USER_ID, "rag-feedback-" + FEEDBACK_USER_ID);
        // 向聊天会话写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_chat_session
                    (id, session_no, user_id, guest_key_hash, title, status, last_message_at, expires_at, version,
                     created_at, updated_at)
                VALUES (?, ?, ?, NULL, 'Feedback session', 'ACTIVE', ?, ?, 0, ?, ?)
                """, FEEDBACK_SESSION_ID, FEEDBACK_SESSION_NO, FEEDBACK_USER_ID, NOW, NOW.plusDays(30), NOW, NOW);
        // 向聊天消息写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_chat_message
                    (id, message_no, session_id, sequence_no, sender_type, sender_user_id, content, content_hash,
                     status, token_count, created_at)
                VALUES (?, ?, ?, 0, 'ASSISTANT', NULL, 'answer', ?, 'COMPLETED', 1, ?)
                """, FEEDBACK_ASSISTANT_MESSAGE_ID, FEEDBACK_ASSISTANT_MESSAGE_NO, FEEDBACK_SESSION_ID,
                // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
                digest("answer"), NOW);
        // 向聊天消息写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_chat_message
                    (id, message_no, session_id, sequence_no, sender_type, sender_user_id, content, content_hash,
                     status, token_count, created_at)
                VALUES (?, ?, ?, 1, 'USER', ?, 'question', ?, 'COMPLETED', 1, ?)
                """, FEEDBACK_USER_MESSAGE_ID, FEEDBACK_USER_MESSAGE_NO, FEEDBACK_SESSION_ID, FEEDBACK_USER_ID,
                // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
                digest("question"), NOW);
    }

    // 移除当前反馈测试创建的数据，使其他用例不受关联记录影响。
    private void cleanupFeedbackFixture() {
        // 移除消息反馈中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ai_message_feedback WHERE message_id IN (?, ?)",
                // 绑定本次调用的参数：FEEDBACK_ASSISTANT_MESSAGE_ID, FEEDBACK_USER_MESSAGE_ID；所属方、记录范围和预期值由当前场景明确给定。
                FEEDBACK_ASSISTANT_MESSAGE_ID, FEEDBACK_USER_MESSAGE_ID);
        // 移除聊天消息中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ai_chat_message WHERE id IN (?, ?)",
                // 绑定本次调用的参数：FEEDBACK_ASSISTANT_MESSAGE_ID, FEEDBACK_USER_MESSAGE_ID；所属方、记录范围和预期值由当前场景明确给定。
                FEEDBACK_ASSISTANT_MESSAGE_ID, FEEDBACK_USER_MESSAGE_ID);
        // 移除聊天会话中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ai_chat_session WHERE id = ?", FEEDBACK_SESSION_ID);
        // 移除用户账户中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM sys_user WHERE id = ?", FEEDBACK_USER_ID);
    }

    // 准备消息历史、引用和所属方夹具，覆盖分页与可见性。
    private void resetHistoryFixture() {
        // 移除当前会话历史与引用夹具，隔离后续用例。
        cleanupHistoryFixture();
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, 'test-password-hash', 'History User', 'ACTIVE')
                """, HISTORY_USER_ID, "rag-history-" + HISTORY_USER_ID);
        // 向聊天会话写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_chat_session
                    (id, session_no, user_id, guest_key_hash, title, status, last_message_at, expires_at, version,
                     created_at, updated_at)
                VALUES (?, ?, ?, NULL, 'History session', 'ACTIVE', ?, ?, 0, ?, ?)
                """, HISTORY_SESSION_ID, HISTORY_SESSION_NO, HISTORY_USER_ID, NOW, NOW.plusDays(30), NOW, NOW);
        // 向聊天消息写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_chat_message
                    (id, message_no, session_id, sequence_no, sender_type, sender_user_id, content, content_hash,
                     status, trace_id, token_count, created_at)
                VALUES (?, ?, ?, 0, 'USER', ?, 'question', ?, 'COMPLETED', NULL, 1, ?),
                       (?, ?, ?, 1, 'ASSISTANT', NULL, 'answer', ?, 'COMPLETED', ?, 1, ?)
                """, HISTORY_USER_MESSAGE_ID, HISTORY_USER_MESSAGE_NO, HISTORY_SESSION_ID, HISTORY_USER_ID,
                // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
                digest("question"), NOW, HISTORY_ASSISTANT_MESSAGE_ID, HISTORY_ASSISTANT_MESSAGE_NO,
                // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
                HISTORY_SESSION_ID, digest("answer"), HISTORY_TRACE_ID, NOW);
        // 向消息引用写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_message_citation
                    (id, message_id, ordinal, source_title_snapshot, source_version_snapshot, page_no, quote_snapshot)
                VALUES (?, ?, 1, 'Returns policy', 2, 3, 'Seven days')
                """, 88050205L, HISTORY_ASSISTANT_MESSAGE_ID);
    }

    // 移除当前会话历史与引用夹具，隔离后续用例。
    private void cleanupHistoryFixture() {
        // 移除消息引用中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ai_message_citation WHERE message_id = ?", HISTORY_ASSISTANT_MESSAGE_ID);
        // 移除聊天消息中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ai_chat_message WHERE id IN (?, ?)",
                // 绑定本次调用的参数：HISTORY_USER_MESSAGE_ID, HISTORY_ASSISTANT_MESSAGE_ID；所属方、记录范围和预期值由当前场景明确给定。
                HISTORY_USER_MESSAGE_ID, HISTORY_ASSISTANT_MESSAGE_ID);
        // 移除聊天会话中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ai_chat_session WHERE id = ?", HISTORY_SESSION_ID);
        // 移除用户账户中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM sys_user WHERE id = ?", HISTORY_USER_ID);
    }

    // 在独立事务内向会话追加消息，返回数据库分配的序号。
    // 参数 owner：会话所属用户或游客凭证摘要；messageId：消息数据库主键；messageNo：消息公开编号；content：消息或文档内容。
    private Integer appendInTransaction(ConversationOwner owner, long messageId, String messageNo, String content) {
        // 返回tx.execute(status -> {，供场景后续操作或断言复用。
        return tx.execute(status -> {
            // 保存 会话记录，供后续测试步骤使用。
            var session = repository.findOwnedActiveSessionForUpdate(SESSION_ID, owner, NOW).orElseThrow();
            // 返回repository.appendMessage(messageId, messageNo, session, ChatSenderType.USER, null, content,，供场景后续操作或断言复用。
            return repository.appendMessage(messageId, messageNo, session, ChatSenderType.USER, null, content,
                    // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
                    digest(content), ChatMessageStatus.COMPLETED, null, 0, null, NOW).sequenceNo();
        });
    }

    // 有界等待并发追加结果，将线程异常转换为明确的测试失败。
    // 参数 future：异步执行结果。
    private Integer getUnchecked(Future<Integer> future) {
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 返回future.get()，供场景后续操作或断言复用。
            return future.get();
        // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
        } catch (Exception exception) {
            // 当前测试前置条件或等待结果不成立，直接报告断言失败。
            throw new AssertionError(exception);
        }
    }

    // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
    // 参数 value：本次设置或核对的目标值。
    private static byte[] digest(String value) {
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 对 UTF-8 内容计算摘要，用于内容一致性或幂等键比较。
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
        } catch (java.security.NoSuchAlgorithmException exception) {
            // 当前测试前置条件或等待结果不成立，直接报告断言失败。
            throw new AssertionError(exception);
        }
    }
}
