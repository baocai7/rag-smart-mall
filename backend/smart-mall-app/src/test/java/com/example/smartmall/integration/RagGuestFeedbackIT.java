// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;

// 引入数据库主键生成器，避免并发夹具主键冲突。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.*;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.infrastructure.JdbcRagConversationRepository;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.ApiException;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.ErrorCode;
// 引入追踪标识生成相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Java 测试字节流与本地响应处理工具。
import java.nio.charset.StandardCharsets;
// 引入 Java 合成内容与身份凭证摘要工具。
import java.security.MessageDigest;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.LocalDateTime;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.*;
// 引入数据库迁移工具，使用项目真实表结构和约束。
import org.flywaydb.core.Flyway;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.jdbc.datasource.*;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.support.TransactionTemplate;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.*;

// 合成反馈夹具只写入可丢弃测试数据库，不涉及共享开发数据或其清理 SQL。
/** Synthetic fixtures in a disposable database; no shared development data or cleanup SQL. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证游客消息反馈及会话认领的集成行为。
class RagGuestFeedbackIT {
    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("rag_guest_feedback_it").withUsername("test").withPassword("test");
    // 保存 直接核对数据库事实的 JDBC 模板，供本类场景共享。
    static JdbcTemplate jdbc;
    // 保存 被测持久化仓储，供本类场景共享。
    static JdbcRagConversationRepository repository;
    // 保存 事务边界控制器，供本类场景共享。
    static TransactionTemplate tx;
    // 创建追踪号生成器，将请求、审计与模型事实关联起来。
    static final TraceIdGenerator IDS = new TraceIdGenerator();
    // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
    static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 19, 6, 0);

    // 在本类所有用例前初始化共享依赖。
    @BeforeAll
    // 准备容器客户端、迁移及本类共享业务夹具。
    static void prepare() {
        // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        // 创建连接测试 MySQL 的数据源。
        var ds = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        // 创建直接核对数据库事实的 SQL 模板。
        jdbc = new JdbcTemplate(ds);
        // 创建 JdbcRagConversationRepository，通过真实 SQL 读取或写入相应业务记录。
        repository = new JdbcRagConversationRepository(jdbc,new com.example.smartmall.rag.infrastructure.GuidePlanSnapshotReader());
        // 建立显式 Spring 事务边界。
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证游客反复评价只更新一条反馈，且不会被错误记作 user_id=0。
    void guestCanUpdateOnlyOneFeedbackAndNeverBecomesUserZero() {
        // 建立当前用例隔离的合成数据与服务依赖。
        var fixture = fixture();
        // 提交当前消息所属方的反馈。
        var first = feedback(fixture, fixture.owner(), 1);
        // 提交当前消息所属方的反馈。
        var updated = feedback(fixture, fixture.owner(), -1);
        // 断言 first.userId()为空。
        assertThat(first.userId()).isNull();
        // 断言 updated.id()等于 first.id()。
        assertThat(updated.id()).isEqualTo(first.id());
        // 断言 updated.createdAt()等于 first.createdAt()。
        assertThat(updated.createdAt()).isEqualTo(first.createdAt());
        // 断言 updated.rating()等于 -1。
        assertThat(updated.rating()).isEqualTo(-1);
        // 断言 消息反馈记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_feedback WHERE message_id = ?",
                // 断言 上一行选定的业务结果等于 1。
                Integer.class, fixture.messageId())).isEqualTo(1);
        // 断言 消息反馈的 guest_key_hash 查询值恰好按顺序包含 fixture.owner(。
        assertThat(jdbc.queryForObject("SELECT guest_key_hash FROM ai_message_feedback WHERE id = ?",
                // 断言 上一行选定的业务结果恰好按顺序包含 fixture.owner(。
                byte[].class, first.id())).containsExactly(fixture.owner().guestKeyHashCopy());
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证其他游客和无关用户不能覆盖原反馈。
    void wrongGuestAndUnrelatedUserCannotOverwriteFeedback() {
        // 建立当前用例隔离的合成数据与服务依赖。
        var fixture = fixture();
        // 提交当前消息所属方的反馈。
        var original = feedback(fixture, fixture.owner(), 1);
        // 构造用户或游客的会话所属方。
        assertNotFound(() -> feedback(fixture, new ConversationOwner(null, digest("other-browser")), -1));
        // 构造用户或游客的会话所属方。
        assertNotFound(() -> feedback(fixture, new ConversationOwner(user(), null), -1));
        // 断言 消息反馈的 rating 查询值等于 1。
        assertThat(jdbc.queryForObject("SELECT rating FROM ai_message_feedback WHERE id = ?",
                // 断言 上一行选定的业务结果等于 1。
                Integer.class, original.id())).isEqualTo(1);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证过期与已删除会话不再接受反馈。
    void expiredAndDeletedSessionsCannotReceiveFeedback() {
        // 逐个处理 new String[]，验证每条记录或等待每个并发结果。
        for (String mutation : new String[] {
                // 补充当前合成请求、断言或证据的文本参数。
                "expires_at = '2026-10-18 00:00:00'", "status = 'DELETED', deleted_at = CURRENT_TIMESTAMP(3)"}) {
            // 建立当前用例隔离的合成数据与服务依赖。
            var fixture = fixture();
            // 更新聊天会话的 " + mutation +，构造当前测试需要的状态或故障条件。
            jdbc.update("UPDATE ai_chat_session SET " + mutation + " WHERE id = ?", fixture.sessionId());
            // 要求资源不可见错误，验证所属方隔离。
            assertNotFound(() -> feedback(fixture, fixture.owner(), 1));
            // 断言 消息反馈记录数为零。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_feedback WHERE message_id = ?",
                    // 断言 上一行选定的业务结果为零。
                    Integer.class, fixture.messageId())).isZero();
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证未完成、用户发言和已删除消息均不接受助手反馈。
    void unfinishedUserAndDeletedMessagesCannotReceiveFeedback() {
        // 逐个处理 new String[] {"status = 'STREAMING'", "sender_type = 'USER'",，验证每条记录或等待每个并发结果。
        for (String mutation : new String[] {"status = 'STREAMING'", "sender_type = 'USER'",
                // 补充当前合成请求、断言或证据的文本参数。
                "deleted_at = CURRENT_TIMESTAMP(3)"}) {
            // 建立当前用例隔离的合成数据与服务依赖。
            var fixture = fixture();
            // 更新聊天消息的 " + mutation +，构造当前测试需要的状态或故障条件。
            jdbc.update("UPDATE ai_chat_message SET " + mutation + " WHERE id = ?", fixture.messageId());
            // 要求资源不可见错误，验证所属方隔离。
            assertNotFound(() -> feedback(fixture, fixture.owner(), 1));
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证认领会话同时迁移既有反馈，旧游客凭证立即失效。
    void claimingSessionTransfersExistingFeedbackAndRevokesGuestProof() {
        // 建立当前用例隔离的合成数据与服务依赖。
        var fixture = fixture();
        // 提交当前消息所属方的反馈。
        var first = feedback(fixture, fixture.owner(), 1);
        // 插入反馈场景的合成注册用户并返回其主键。
        long userId = user();
        // 断言 repository.claimGuestSession(fixture.sessionNo(),等于 userId。
        tx.executeWithoutResult(status -> assertThat(repository.claimGuestSession(fixture.sessionNo(),
                // 断言 上一行选定的业务结果为真。
                fixture.owner(), userId, IDS.next(), NOW)).isTrue());
        // 断言 消息反馈的 user_id 查询值等于 userId。
        assertThat(jdbc.queryForObject("SELECT user_id FROM ai_message_feedback WHERE id = ?",
                // 断言 上一行选定的业务结果等于 userId。
                Long.class, first.id())).isEqualTo(userId);
        // 断言 消息反馈的 guest_key_hash 查询值等于 first.id()。
        assertThat(jdbc.queryForObject("SELECT guest_key_hash FROM ai_message_feedback WHERE id = ?",
                // 断言 上一行选定的业务结果为空。
                byte[].class, first.id())).isNull();
        // 要求资源不可见错误，验证所属方隔离。
        assertNotFound(() -> feedback(fixture, fixture.owner(), -1));
        // 构造用户或游客的会话所属方。
        var updated = feedback(fixture, new ConversationOwner(userId, null), -1);
        // 断言 updated.id()等于 first.id()。
        assertThat(updated.id()).isEqualTo(first.id());
        // 断言 updated.userId()等于 userId。
        assertThat(updated.userId()).isEqualTo(userId);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 让认领审计失败，验证会话和反馈所属方迁移都回滚。
    void auditFailureRollsBackSessionAndFeedbackTransfer() {
        // 建立当前用例隔离的合成数据与服务依赖。
        var fixture = fixture();
        // 提交当前消息所属方的反馈。
        var first = feedback(fixture, fixture.owner(), 1);
        // 插入反馈场景的合成注册用户并返回其主键。
        long userId = user();
        // 验证该故障路径被拒绝，并抛出 org.springframework.dao.DataAccessException。
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> repository.claimGuestSession(
                // 绑定本次调用的参数：fixture.sessionNo(), fixture.owner(), userId, "x".repeat(40), NOW；所属方、记录范围和预期值由当前场景明确给定。
                fixture.sessionNo(), fixture.owner(), userId, "x".repeat(40), NOW)))
                // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        // 断言 feedback(fixture, fixture.owner(), -1).id()等于 first.id()。
        assertThat(feedback(fixture, fixture.owner(), -1).id()).isEqualTo(first.id());
        // 断言 聊天会话的 user_id 查询值为真。
        assertThat(jdbc.queryForObject("SELECT user_id FROM ai_chat_session WHERE id = ?",
                // 断言 上一行选定的业务结果为空。
                Long.class, fixture.sessionId())).isNull();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 并发认领和游客反馈，验证反馈等待认领提交后拒绝旧游客凭证。
    void concurrentGuestFeedbackWaitsForClaimThenRejectsOldProof() throws Exception {
        // 建立当前用例隔离的合成数据与服务依赖。
        var fixture = fixture();
        // 提交当前消息所属方的反馈。
        var first = feedback(fixture, fixture.owner(), 1);
        // 插入反馈场景的合成注册用户并返回其主键。
        long userId = user();
        // 创建并发信号闩以固定测试交错顺序。
        var claimed = new CountDownLatch(1);
        // 创建并发信号闩以固定测试交错顺序。
        var release = new CountDownLatch(1);
        // 创建并发信号闩以固定测试交错顺序。
        var feedbackStarted = new CountDownLatch(1);
        // 创建场景所需线程池，支持受控并发或心跳调度。
        var executor = Executors.newFixedThreadPool(2);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
            var claim = executor.submit(() -> tx.executeWithoutResult(status -> {
                // 选取repository.claimGuestSession(fixture.sessionNo(), fixture.owner(), userId, IDS.next(), NOW)作为断言对象，后续检查其值、状态或可见性。
                assertThat(repository.claimGuestSession(fixture.sessionNo(), fixture.owner(), userId, IDS.next(), NOW))
                        // 断言 上一行选定的业务结果为真。
                        .isTrue();
                // 释放对应信号闩，让等待线程继续处理。
                claimed.countDown();
                // 在指定超时内等待并发屏障或业务条件成立。
                await(release);
            }));
            // 断言 claimed.await(5, TimeUnit.SECONDS)为真。
            assertThat(claimed.await(5, TimeUnit.SECONDS)).isTrue();
            // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
            var late = executor.submit(() -> {
                // 释放对应信号闩，让等待线程继续处理。
                feedbackStarted.countDown();
                // 要求资源不可见错误，验证所属方隔离。
                assertNotFound(() -> feedback(fixture, fixture.owner(), -1));
            });
            // 断言 feedbackStarted.await(5, TimeUnit.SECONDS)为真。
            assertThat(feedbackStarted.await(5, TimeUnit.SECONDS)).isTrue();
            // 释放对应信号闩，让等待线程继续处理。
            release.countDown();
            // 在有限超时内取得异步结果，确保并发操作实际完成。
            claim.get(5, TimeUnit.SECONDS);
            // 在有限超时内取得异步结果，确保并发操作实际完成。
            late.get(5, TimeUnit.SECONDS);
            // 断言 消息反馈的 rating 查询值等于 1。
            assertThat(jdbc.queryForObject("SELECT rating FROM ai_message_feedback WHERE id = ?",
                    // 断言 上一行选定的业务结果等于 1。
                    Integer.class, first.id())).isEqualTo(1);
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 释放对应信号闩，让等待线程继续处理。
            release.countDown();
            // 请求中断测试线程池任务并关闭执行器。
            executor.shutdownNow();
        }
    }

    // 在真实事务内写入消息所属方的评分与原因。
    // 参数 fixture：合成测试数据与所属方；owner：会话所属用户或游客凭证摘要；rating：反馈评分。
    private RagMessageFeedback feedback(Fixture fixture, ConversationOwner owner, int rating) {
        // 返回tx.execute(status -> repository.saveOwnedFeedback(fixture.messageNo(), owner,，供场景后续操作或断言复用。
        return tx.execute(status -> repository.saveOwnedFeedback(fixture.messageNo(), owner,
                // 绑定反馈评分、原因、说明与写入时刻，验证同一所属方更新原反馈。
                rating, RagFeedbackReason.NOT_RELEVANT, "synthetic feedback", NOW));
    }

    // 建立当前用例隔离的合成数据与服务依赖。
    private Fixture fixture() {
        // 构造用户或游客的会话所属方。
        var owner = new ConversationOwner(null, digest(IDS.next()));
        // 保存 会话主键，供后续测试步骤使用。
        long sessionId = IdWorker.getId();
        // 保存 sessionNo，供后续测试步骤使用。
        String sessionNo = IDS.next();
        // 保存 消息主键，供后续测试步骤使用。
        long messageId = IdWorker.getId();
        // 保存 messageNo，供后续测试步骤使用。
        String messageNo = IDS.next();
        // 为当前测试依赖提供回调，在实际调用时按本场景设定处理参数和结果。
        tx.executeWithoutResult(status -> {
            // 创建具有指定所属方和有效期的聊天会话。
            var session = repository.createSession(sessionId, sessionNo, owner, null,
                    // 补充当前合成请求、断言或证据的文本参数。
                    "Synthetic feedback session", NOW, NOW.plusDays(30));
            // 向会话追加具有确定状态和内容摘要的消息。
            repository.appendMessage(messageId, messageNo, session, ChatSenderType.ASSISTANT, null,
                    // 补充当前合成请求、断言或证据的文本参数。
                    "synthetic answer", digest("synthetic answer"), ChatMessageStatus.COMPLETED, null, 1, null, NOW);
        });
        // 把本轮创建的会话、消息标识与所属方绑定为可复用夹具，并返回该测试对象。
        return new Fixture(sessionId, sessionNo, messageId, messageNo, owner);
    }

    // 插入反馈场景的合成注册用户并返回其主键。
    private long user() {
        // 保存 当前测试记录标识，供后续测试步骤使用。
        long id = IdWorker.getId();
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, ?, 'fixture', 'Test', 'ACTIVE')",
                // 绑定本次调用的参数：id, "guest-feedback-" + id；所属方、记录范围和预期值由当前场景明确给定。
                id, "guest-feedback-" + id);
        // 返回当前测试记录标识，供场景后续操作或断言复用。
        return id;
    }

    // 计算输入的 SHA-256 摘要，生成所有权凭证或内容摘要。
    // 参数 text：需要摘要或编码的合成文本。
    private static byte[] digest(String text) {
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 对 UTF-8 内容计算摘要，用于内容一致性或幂等键比较。
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
        } catch (java.security.NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
    }

    // 要求调用返回资源不存在错误，验证资源归属及可见性。
    // 参数 action：需要触发并核对错误的业务调用。
    private void assertNotFound(org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        // 验证该故障路径被拒绝，并抛出 ApiException。
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                // 断言 上一行选定的业务结果等于 ErrorCode.RESOURCE_NOT_FOUND。
                .extracting(error -> ((ApiException) error).errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    // 在有限等待时间内等待指定条件或并发屏障，超时使测试失败。
    // 参数 latch：需要等待的并发同步信号。
    private void await(CountDownLatch latch) {
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 按 (!latch.await(5, TimeUnit.SECONDS) 条件决定是否处理当前请求或退出等待。
            if (!latch.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Test transaction timed out.");
        // 捕获并发等待中断，按测试约定恢复中断标记并退出等待。
        // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
        } catch (InterruptedException exception) { Thread.currentThread().interrupt(); throw new IllegalStateException(exception); }
    }

    // 把当前夹具的标识、所属方等关联数据绑定为不可变记录，供后续断言复用。
    private record Fixture(long sessionId, String sessionNo, long messageId, String messageNo,
            // 保存夹具的会话所属方，使反馈及认领断言始终使用同一身份边界。
            ConversationOwner owner) { }
}
