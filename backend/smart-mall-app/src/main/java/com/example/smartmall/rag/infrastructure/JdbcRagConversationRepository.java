// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.ChatMessage;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.ChatMessageStatus;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.ChatSenderType;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.ChatSession;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagConversationRepository;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagFeedbackReason;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagMessageFeedback;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagMessageCitation;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagMessageView;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagOwnedAssistantStream;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.GuidePlanProjection;
// 引入统一 ID 生成器，为新增持久化记录分配主键。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 JDBC 结果或时间类型，在数据库行和领域快照之间转换。
import java.sql.Timestamp;
// 引入时长或日期时间类型，表达过期、超时和持久化时间。
import java.time.LocalDateTime;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.List;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.ArrayList;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.LinkedHashMap;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.Map;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.Optional;
// 引入 JDBC 模板，通过参数绑定执行关系数据库读写。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Repository;
// 引入事务边界，保证关联数据库操作在同一事务内完成。
import org.springframework.transaction.annotation.Transactional;

// 注册为 Spring 数据访问适配器，参与依赖注入。
@Repository
// 实现会话归属校验、消息顺序追加、状态转换、游客认领与用户反馈的 JDBC 持久化。
public class JdbcRagConversationRepository implements RagConversationRepository {

    // Worker status/error updates replace their own metadata but cannot erase or rewrite the admitted guide snapshot.
    // 消息状态转换时替换工作线程自己的元数据；若已包含 guideTurnId，SQL 强制保留准入时的轮次、槽位和修订，避免被生成线程覆盖。
    private static final String TRANSITION_METADATA = """
            CASE WHEN JSON_CONTAINS_PATH(metadata_json,'one','$.guideTurnId') THEN
              JSON_SET(COALESCE(CAST(? AS JSON),JSON_OBJECT()),
                '$.guideTurnId',JSON_EXTRACT(metadata_json,'$.guideTurnId'),
                '$.guideSlots',JSON_EXTRACT(metadata_json,'$.guideSlots'),
                '$.guideRound',JSON_EXTRACT(metadata_json,'$.guideRound'),
                '$.guideRevision',JSON_EXTRACT(metadata_json,'$.guideRevision'))
            ELSE CAST(? AS JSON) END
            """;

    // JDBC 访问入口；SQL 参数均通过绑定传入。
    private final JdbcTemplate jdbc;
    // 严格校验历史消息中导购计划快照的读取器。
    private final GuidePlanSnapshotReader guidePlans;

    // 保存 JDBC 访问入口与严格导购计划读取器，分别负责持久化和历史快照展示。
    public JdbcRagConversationRepository(JdbcTemplate jdbc,GuidePlanSnapshotReader guidePlans) {
        // 保存构造参数：JDBC 访问入口；SQL 参数均通过绑定传入。
        this.jdbc = jdbc;
        // 保存构造参数：严格校验历史消息中导购计划快照的读取器。
        this.guidePlans = guidePlans;
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 验证 actorId 对应用户仍有效，并通过有效 CUSTOMER 角色拥有管理本人 AI 会话的权限。
    public boolean canManageOwnSession(long actorId) {
        // 通过有效用户、角色、角色权限和权限记录验证本人会话管理权，只接受明确 true。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='ai-session:manage-own'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 写入带归属证明的 ACTIVE 会话，初始化版本和时间后重新读取持久化结果。
    public ChatSession createSession(long id, String sessionNo, ConversationOwner owner, Long productId,
            // title 为展示标题，now 为创建基准，expiresAt 限制游客或临时会话有效期。
            String title, LocalDateTime now, LocalDateTime expiresAt) {
        // 创建会话行，记录用户 ID 或游客哈希，并初始化 ACTIVE 状态和版本零。
        jdbc.update("""
                INSERT INTO ai_chat_session
                    (id, session_no, user_id, guest_key_hash, product_id, title, status,
                     last_message_at, expires_at, version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, 0, ?, ?)
                """, id, sessionNo, owner.userId(), owner.guestKeyHashCopy(), productId, title,
                // 依次写入最近消息时间、到期时间与创建时间。
                Timestamp.valueOf(now), Timestamp.valueOf(expiresAt), Timestamp.valueOf(now),
                // 初始化更新时间与创建时间一致。
                Timestamp.valueOf(now));
        // 按数据库主键重新读取会话，返回空值表示记录不存在。
        return findById(id).orElseThrow(() -> new IllegalStateException("Conversation session was not created."));
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 按会话标识和当前归属查询未删除、未过期的 ACTIVE 会话，并加行锁串行化写操作。
    public Optional<ChatSession> findOwnedActiveSessionForUpdate(long sessionId, ConversationOwner owner,
            // 用 now 过滤已过期会话；本方法会加数据库行锁。
            LocalDateTime now) {
        // 准备按主键查询未删除、未过期 ACTIVE 会话的 SQL。
        String sql = """
                SELECT id, session_no, user_id, product_id, title, status, last_message_at,
                       expires_at, version, created_at, updated_at
                  FROM ai_chat_session
                 WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                   AND (expires_at IS NULL OR expires_at > ?)
                """;
        // 登录用户分支要求 user_id 匹配且不再保留游客归属。
        if (owner.userId() != null) {
            // 登录用户查询附加行锁，串行化认领、删除与追加。
            sql += " AND user_id = ? AND guest_key_hash IS NULL FOR UPDATE";
            // 执行登录用户归属条件与行锁查询。
            return jdbc.query(sql, resultSet -> resultSet.next()
                    // 找到行时转换为会话，否则返回空，绑定数据库主键。
                    ? Optional.of(mapSession(resultSet)) : Optional.empty(), sessionId,
                    // 绑定当前时间和用户 ID，校验有效期与归属。
                    Timestamp.valueOf(now), owner.userId());
        }
        // 游客查询同时要求尚未认领和哈希匹配，并锁住会话行。
        sql += " AND user_id IS NULL AND guest_key_hash = ? FOR UPDATE";
        // 执行尚未认领的游客会话行锁查询。
        return jdbc.query(sql, resultSet -> resultSet.next()
                // 游客查询同样映射为可选会话，绑定数据库主键。
                ? Optional.of(mapSession(resultSet)) : Optional.empty(), sessionId,
                // 绑定当前时间与游客哈希副本，避免泄露可变内部数组。
                Timestamp.valueOf(now), owner.guestKeyHashCopy());
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 按会话标识和当前归属查询未删除、未过期的 ACTIVE 会话，并加行锁串行化写操作。
    public Optional<ChatSession> findOwnedActiveSessionForUpdate(String sessionNo, ConversationOwner owner,
            // 公开会话号查询也使用当前时间过滤过期记录。
            LocalDateTime now) {
        // 准备按公开 session_no 查询有效会话的 SQL。
        String sql = """
                SELECT id, session_no, user_id, product_id, title, status, last_message_at,
                       expires_at, version, created_at, updated_at
                  FROM ai_chat_session
                 WHERE session_no = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                   AND (expires_at IS NULL OR expires_at > ?)
                """;
        // 登录用户分支要求 user_id 匹配且不再保留游客归属。
        if (owner.userId() != null) {
            // 登录用户查询附加行锁，串行化认领、删除与追加。
            sql += " AND user_id = ? AND guest_key_hash IS NULL FOR UPDATE";
            // 按会话号执行登录用户归属与行锁查询。
            return jdbc.query(sql, resultSet -> resultSet.next()
                    // 将结果行转为 Optional，会话不存在则为空。
                    ? Optional.of(mapSession(resultSet)) : Optional.empty(), sessionNo,
                    // 绑定当前时间和登录用户 ID。
                    Timestamp.valueOf(now), owner.userId());
        }
        // 游客查询同时要求尚未认领和哈希匹配，并锁住会话行。
        sql += " AND user_id IS NULL AND guest_key_hash = ? FOR UPDATE";
        // 按会话号执行未认领游客归属查询并加行锁。
        return jdbc.query(sql, resultSet -> resultSet.next()
                // 查询结果为空时不暴露其他归属会话。
                ? Optional.of(mapSession(resultSet)) : Optional.empty(), sessionNo,
                // 绑定当前时间和游客哈希副本。
                Timestamp.valueOf(now), owner.guestKeyHashCopy());
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 按当前归属列出未过期会话，按最近消息时间倒序并限制返回数量。
    public List<ChatSession> findOwnedActiveSessions(ConversationOwner owner, int limit) {
        // 按登录用户或游客两种互斥身份生成归属过滤片段。
        String ownerPredicate = owner.userId() != null
                // 登录会话要求用户 ID 匹配且游客哈希为空。
                ? "user_id = ? AND guest_key_hash IS NULL"
                // 游客会话要求用户 ID 为空且游客哈希匹配。
                : "user_id IS NULL AND guest_key_hash = ?";
        // 只选择 ACTIVE 且未删除、未过期会话。
        String sql = """
                SELECT id, session_no, user_id, product_id, title, status, last_message_at,
                       expires_at, version, created_at, updated_at
                  FROM ai_chat_session
                 WHERE status = 'ACTIVE' AND deleted_at IS NULL
                   AND (expires_at IS NULL OR expires_at > UTC_TIMESTAMP(3))
                """ + " AND " + ownerPredicate
                // 按最后消息时间与主键倒序，LIMIT 限制结果数。
                + " ORDER BY last_message_at DESC, id DESC LIMIT ?";
        // 绑定登录用户 ID 或游客哈希副本，与归属过滤条件对应。
        Object ownerValue = owner.userId() != null ? owner.userId() : owner.guestKeyHashCopy();
        // 绑定归属值和分页上限并逐行映射为领域会话。
        return jdbc.query(sql, (resultSet, rowNum) -> mapSession(resultSet), ownerValue, limit);
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 仅将属于当前归属方的会话标记删除，返回是否恰好修改一条记录。
    public boolean softDeleteOwnedSession(String sessionNo, ConversationOwner owner, LocalDateTime now) {
        // 按登录用户或游客两种互斥身份生成归属过滤片段。
        String ownerPredicate = owner.userId() != null
                // 登录用户软删除只能匹配纯用户归属。
                ? "user_id = ? AND guest_key_hash IS NULL"
                // 游客软删除只能匹配尚未认领的游客归属。
                : "user_id IS NULL AND guest_key_hash = ?";
        // 软删除只修改状态、删除时间和更新时间，保留历史记录。
        String sql = "UPDATE ai_chat_session SET status = 'DELETED', deleted_at = ?, updated_at = ?"
                // 用会话号、未删除条件和当前归属共同限制更新范围。
                + " WHERE session_no = ? AND status <> 'DELETED' AND deleted_at IS NULL AND " + ownerPredicate;
        // 绑定登录用户 ID 或游客哈希副本，与归属过滤条件对应。
        Object ownerValue = owner.userId() != null ? owner.userId() : owner.guestKeyHashCopy();
        // 准备软删除所需时间、会话编号和归属参数；两个身份分支参数顺序一致。
        Object[] args = owner.userId() != null
                // 用户分支依次传入删除时间、更新时间、会话编号和用户 ID。
                ? new Object[] { Timestamp.valueOf(now), Timestamp.valueOf(now), sessionNo, ownerValue }
                // 游客分支参数顺序相同，最后一个值为游客哈希。
                : new Object[] { Timestamp.valueOf(now), Timestamp.valueOf(now), sessionNo, ownerValue };
        // 以受影响行数判断是否成功软删除当前归属的一条会话。
        return jdbc.update(sql, args) == 1;
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 在 Spring 事务中执行；readOnly 为只读提示，写操作由事务保持一致。
    @Transactional
    // 以游客哈希证明原归属，将会话和反馈迁移到登录用户，并在同一事务写入审计。
    public boolean claimGuestSession(String sessionNo, ConversationOwner guestOwner, long userId,
            // traceId 关联认领审计，now 同时作为有效期判断与更新时间。
            String traceId, LocalDateTime now) {
        // 只有匹配原游客证明的有效会话才能原子迁移为登录用户归属。
        int updated = jdbc.update("""
                UPDATE ai_chat_session
                   SET user_id = ?, guest_key_hash = NULL, version = version + 1, updated_at = ?
                 WHERE session_no = ? AND user_id IS NULL AND guest_key_hash = ?
                   AND status = 'ACTIVE' AND deleted_at IS NULL
                   AND (expires_at IS NULL OR expires_at > ?)
                """, userId, Timestamp.valueOf(now), sessionNo, guestOwner.guestKeyHashCopy(),
                // 认领发生时会话必须仍未过期。
                Timestamp.valueOf(now));
        // 没有恰好认领一条有效游客会话，视为归属失效或并发认领失败。
        if (updated != 1) {
            // 未修改一条记录说明归属或有效性条件已失效。
            return false;
        }
        // 会话认领成功后，同事务把原游客对此会话的反馈归属迁移到用户。
        jdbc.update("""
                UPDATE ai_message_feedback f
                  JOIN ai_chat_message m ON m.id = f.message_id
                  JOIN ai_chat_session s ON s.id = m.session_id
                   SET f.user_id = ?, f.guest_key_hash = NULL
                 WHERE s.session_no = ? AND s.user_id = ?
                   AND f.user_id IS NULL AND f.guest_key_hash = ?
                """, userId, sessionNo, userId, guestOwner.guestKeyHashCopy());
        // 写认领成功审计，保留操作者、目标会话和认领前后归属类型。
        jdbc.update("""
                INSERT INTO sys_audit_log
                  (id, trace_id, actor_user_id, actor_role_code, action_code,
                   target_type, target_id, result_code, before_json, after_json, created_at)
                VALUES (?, ?, ?, 'CUSTOMER', 'RAG_SESSION_CLAIMED', 'AI_CHAT_SESSION', ?,
                        'SUCCESS', CAST(? AS JSON), CAST(? AS JSON), ?)
                """, IdWorker.getId(), traceId, userId, sessionNo,
                // 审计只存 guest/user 类型变化，不记录游客证明或密钥。
                "{\"owner\":\"guest\"}", "{\"owner\":\"user\"}", Timestamp.valueOf(now));
        // 会话迁移、反馈迁移和审计均完成后返回成功。
        return true;
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 校验会话归属后限量读取消息及引用，将一对多联表结果聚合为历史消息视图。
    public List<RagMessageView> findOwnedMessages(String sessionNo, ConversationOwner owner, int limit,
            // 读取上限限制消息数量，now 过滤失效会话。
            LocalDateTime now) {
        // 按登录用户或游客两种互斥身份生成归属过滤片段。
        String ownerPredicate = owner.userId() != null
                // 登录用户只能读取归属于本人且无游客哈希的会话。
                ? "s.user_id = ? AND s.guest_key_hash IS NULL"
                // 游客只能读取未认领且哈希匹配的会话。
                : "s.user_id IS NULL AND s.guest_key_hash = ?";
        // 先限制消息数量，再左连接引用；仅从完成助手消息提取受限导购计划片段。
        String sql = """
                SELECT m.message_no, m.sequence_no, m.sender_type, m.content, m.status, m.created_at, m.guide_plan_json, m.guide_round,
                       c.id AS citation_id, c.ordinal AS citation_ordinal, c.source_title_snapshot,
                       c.source_version_snapshot, c.page_no, c.quote_snapshot, c.product_id
                  FROM (
                       SELECT m.id, m.message_no, m.sequence_no, m.sender_type, m.content, m.status, m.created_at,
                              CASE WHEN m.sender_type='ASSISTANT' AND m.status='COMPLETED' THEN
                                CASE WHEN CHAR_LENGTH(CAST(JSON_EXTRACT(m.metadata_json,'$.guidePlan') AS CHAR))>16000 THEN '!'
                                     ELSE CAST(JSON_EXTRACT(m.metadata_json,'$.guidePlan') AS CHAR) END
                              END AS guide_plan_json,
                              CASE WHEN m.sender_type='ASSISTANT' AND m.status='COMPLETED'
                                   THEN CAST(JSON_EXTRACT(m.metadata_json,'$.guideRound') AS CHAR) END AS guide_round
                         FROM ai_chat_message m
                         JOIN ai_chat_session s ON s.id = m.session_id
                        WHERE s.session_no = ? AND s.status = 'ACTIVE' AND s.deleted_at IS NULL
                          AND (s.expires_at IS NULL OR s.expires_at > ?)
                          AND m.deleted_at IS NULL AND
                """ + ownerPredicate + """
                        ORDER BY m.sequence_no ASC
                        LIMIT ?
                  ) m
                  LEFT JOIN ai_message_citation c ON c.message_id = m.id
                 ORDER BY m.sequence_no ASC, c.ordinal ASC
                """;
        // 绑定登录用户 ID 或游客哈希副本，与归属过滤条件对应。
        Object ownerValue = owner.userId() != null ? owner.userId() : owner.guestKeyHashCopy();
        // 依次绑定会话编号、当前时间、归属凭证和数量上限。
        Object[] args = {sessionNo, Timestamp.valueOf(now), ownerValue, limit};
        // 按消息编号聚合联表行，同时保持 SQL 返回的消息顺序。
        Map<String, MessageViewBuilder> views = new LinkedHashMap<>();
        // 逐行读取消息与引用联表结果，避免一条消息因多条引用重复返回。
        jdbc.query(sql, args, resultSet -> {
            // 读取公开消息编号，作为聚合去重的键。
            String messageNo = resultSet.getString("message_no");
            // 读取会话内的消息序号。
            int sequenceNo = resultSet.getInt("sequence_no");
            // 将数据库发送方文本还原为领域枚举。
            ChatSenderType senderType = ChatSenderType.valueOf(resultSet.getString("sender_type"));
            // 读取消息正文。
            String content = resultSet.getString("content");
            // 将数据库生成状态还原为领域枚举。
            ChatMessageStatus status = ChatMessageStatus.valueOf(resultSet.getString("status"));
            // 把消息创建时间从 JDBC 时间戳转换为本地日期时间。
            LocalDateTime createdAt = resultSet.getTimestamp("created_at").toLocalDateTime();
            // 只读取 SQL 挑出的计划片段与轮次，避免反序列化任意元数据。
            String guidePlan=resultSet.getString("guide_plan_json"),guideRound=resultSet.getString("guide_round");
            // 同一消息第一次出现时建立构建器，后续联表行复用以累计引用。
            MessageViewBuilder builder = views.computeIfAbsent(messageNo, ignored -> new MessageViewBuilder(
                    // 将计划正文与轮次交给严格读取器，失败时只标记计划不可用。
                    messageNo, sequenceNo, senderType, content, status, createdAt,guidePlans.read(guidePlan,guideRound)));
            // 读取可空左连接的引用主键，下一行通过 wasNull 区分不存在与数值零。
            long citationId = resultSet.getLong("citation_id");
            // 只有确实存在引用联表行时才添加引用，避免构造伪引用。
            if (!resultSet.wasNull()) {
                // 把引用序号、来源快照、页码和商品绑定到当前消息。
                builder.citations.add(new RagMessageCitation(citationId, resultSet.getInt("citation_ordinal"),
                        // 读取引用展示用的来源标题快照。
                        resultSet.getString("source_title_snapshot"),
                        // 来源版本快照允许为空，转换为可空 Integer。
                        nullableInteger(resultSet.getObject("source_version_snapshot")),
                        // 页码可空，摘录正文按落库快照读取。
                        nullableInteger(resultSet.getObject("page_no")), resultSet.getString("quote_snapshot"),
                        // 引用可能不绑定商品，保留可空商品 ID。
                        nullableLong(resultSet.getObject("product_id"))));
            }
        });
        // 按聚合顺序构造消息视图列表，每条消息只返回一次。
        return views.values().stream().map(MessageViewBuilder::build).toList();
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 凭 traceId 和归属查找有效助手流，供重连前确认当前用户可访问该流。
    public Optional<RagOwnedAssistantStream> findOwnedAssistantStream(String traceId,
            // 归属与当前时间同时约束可重连的助手流。
            ConversationOwner owner, LocalDateTime now) {
        // 按登录用户或游客两种互斥身份生成归属过滤片段。
        String ownerPredicate = owner.userId() != null
                // 登录用户流只能属于当前用户且不保留游客归属。
                ? " s.user_id = ? AND s.guest_key_hash IS NULL"
                // 游客流必须尚未认领且游客哈希一致。
                : " s.user_id IS NULL AND s.guest_key_hash = ?";
        // 按 traceId 读取有效会话下未删除的助手消息，排除过期或删除会话。
        String sql = """
                SELECT m.trace_id, s.session_no, m.message_no, m.status
                  FROM ai_chat_message m
                  JOIN ai_chat_session s ON s.id = m.session_id
                 WHERE m.trace_id = ? AND m.sender_type = 'ASSISTANT'
                   AND m.deleted_at IS NULL AND s.status <> 'DELETED' AND s.deleted_at IS NULL
                   AND (s.expires_at IS NULL OR s.expires_at > ?)
                   AND""" + ownerPredicate + " LIMIT 1";
        // 绑定登录用户 ID 或游客哈希副本，与归属过滤条件对应。
        Object ownerValue = owner.userId() != null ? owner.userId() : owner.guestKeyHashCopy();
        // 绑定追踪号、当前时间与归属证明，最多映射一个助手流。
        return jdbc.query(sql, resultSet -> resultSet.next()
                // 找到流时读取追踪号并构造归属已验证的流快照。
                ? Optional.of(new RagOwnedAssistantStream(resultSet.getString("trace_id"),
                        // 保留公开会话号和消息号供上层重连使用。
                        resultSet.getString("session_no"), resultSet.getString("message_no"),
                        // 还原当前消息生成状态，决定回放或恢复行为。
                        ChatMessageStatus.valueOf(resultSet.getString("status"))))
                // 未找到满足归属的流返回空 Optional。
                : Optional.empty(), traceId, Timestamp.valueOf(now), ownerValue);
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 在 Spring 事务中执行；readOnly 为只读提示，写操作由事务保持一致。
    @Transactional
    // 先锁会话再锁已完成助手消息，按消息唯一键保存或更新当前归属方的反馈。
    public RagMessageFeedback saveOwnedFeedback(String messageNo, ConversationOwner owner, int rating,
            // 反馈包含评分、可选原因与评论，now 记录首次创建时间。
            RagFeedbackReason reason, String comment, LocalDateTime now) {
        // 先通过公开消息号找到内部消息主键和所属会话。
        var target = jdbc.query("SELECT id, message_no, session_id FROM ai_chat_message WHERE message_no = ?",
                // 目标存在时保存内部消息 ID。
                resultSet -> resultSet.next() ? new MessageTarget(resultSet.getLong("id"),
                        // 同时保留公开消息编号和会话 ID，以便先锁会话后锁消息。
                        resultSet.getString("message_no"), resultSet.getLong("session_id")) : null, messageNo);
        // Lock the session before the message, in the same order as claim/delete/append.
        // A concurrent claim cannot authorize a late write with the old guest proof.
        // 先锁定并验证会话归属，再确认目标为可反馈的完成助手消息。
        if (target == null || findOwnedActiveSessionForUpdate(target.sessionId(), owner, now).isEmpty()
                // 在同一事务锁住消息，防止删除或状态变化与反馈写入竞态。
                || jdbc.queryForList("""
                        SELECT id FROM ai_chat_message WHERE id = ? AND session_id = ?
                          AND sender_type = 'ASSISTANT' AND status = 'COMPLETED'
                          AND deleted_at IS NULL FOR UPDATE
                        """, Long.class, target.messageId(), target.sessionId()).isEmpty()) {
            // 消息不存在、会话不属于当前归属或非已完成助手消息时返回资源不存在。
            throw new com.example.smartmall.shared.error.ApiException(
                    // 统一使用资源不存在错误，避免泄露其他归属的消息存在性。
                    com.example.smartmall.shared.error.ErrorCode.RESOURCE_NOT_FOUND,
                    // 对外仅说明助手消息不可用。
                    "Assistant message was not found.");
        }
        // 按消息唯一键新增或更新反馈；更新评分、原因和评论时保留原创建时间。
        jdbc.update("""
                INSERT INTO ai_message_feedback
                    (id, message_id, user_id, guest_key_hash, rating, reason_code, comment, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE user_id = VALUES(user_id), guest_key_hash = VALUES(guest_key_hash),
                    rating = VALUES(rating), reason_code = VALUES(reason_code),
                    comment = VALUES(comment)
                """, IdWorker.getId(), target.messageId(), owner.userId(), owner.guestKeyHashCopy(), rating,
                // 原因可空，否则使用枚举编码，评论和创建时间通过绑定传入。
                reason == null ? null : reason.name(), comment, Timestamp.valueOf(now));
        // 读取反馈时继续限定当前归属，认领后旧游客凭证无法读取。
        String feedbackOwner = owner.userId() != null
                // 重新读取时仍限定登录用户归属。
                ? "f.user_id = ? AND f.guest_key_hash IS NULL"
                // 游客反馈读取时要求用户归属为空且哈希一致。
                : "f.user_id IS NULL AND f.guest_key_hash = ?";
        // 绑定登录用户 ID 或游客哈希副本，与归属过滤条件对应。
        Object ownerValue = owner.userId() != null ? owner.userId() : owner.guestKeyHashCopy();
        // 读取刚保存的当前归属反馈并映射为领域结果。
        return jdbc.query("""
                SELECT f.id, f.message_id, f.user_id, f.rating, f.reason_code, f.comment, f.created_at
                  FROM ai_message_feedback f
                 WHERE f.message_id = ? AND
                """ + feedbackOwner, resultSet -> resultSet.next() ? new RagMessageFeedback(
                // 保留反馈主键、公开消息号和内部消息主键。
                resultSet.getLong("id"), target.messageNo(), resultSet.getLong("message_id"),
                // 读取可空用户 ID 和评分。
                resultSet.getObject("user_id", Long.class), resultSet.getInt("rating"),
                // 反馈原因缺失时保留 null。
                resultSet.getString("reason_code") == null ? null
                        // 非空原因编码还原为领域枚举。
                        : RagFeedbackReason.valueOf(resultSet.getString("reason_code")),
                // 读取评论与首次创建时间，没有结果则返回 null。
                resultSet.getString("comment"), resultSet.getTimestamp("created_at").toLocalDateTime()) : null,
                // 绑定目标消息 ID 与当前归属值。
                target.messageId(), ownerValue);
    }

    // 保存反馈定位所需的消息主键、公开消息号和会话主键。
    private record MessageTarget(long messageId, String messageNo, long sessionId) { }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 在已锁定会话内分配下一序号，插入消息并推进会话版本和最后消息时间。
    public ChatMessage appendMessage(long messageId, String messageNo, ChatSession session,
            // 记录发送方类型、可选用户 ID、正文及正文摘要。
            ChatSenderType senderType, Long senderUserId, String content, byte[] contentHash,
            // 生成状态、traceId、token 数与 metadataJson 一起入库。
            ChatMessageStatus status, String traceId, int tokenCount, String metadataJson,
            // now 用于消息创建和会话最后活动时间。
            LocalDateTime now) {
        // 查询当前会话最大消息序号加一，追加方需已持有会话行锁。
        Integer nextSequence = jdbc.queryForObject(
                // 按当前会话已有最大序号加一；无消息时首个序号为零。
                "SELECT COALESCE(MAX(sequence_no), -1) + 1 FROM ai_chat_message WHERE session_id = ?",
                // 查询结果为 Integer，绑定当前会话数据库主键。
                Integer.class, session.id());
        // 空会话以零作为首条序号，否则使用查询结果。
        int sequence = nextSequence == null ? 0 : nextSequence;
        // 写入消息编号、序号、发送方、正文与生成状态等快照。
        jdbc.update("""
                INSERT INTO ai_chat_message
                    (id, message_no, session_id, sequence_no, sender_type, sender_user_id,
                     content, content_hash, status, trace_id, token_count, metadata_json, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS JSON), ?)
                """, messageId, messageNo, session.id(), sequence, senderType.name(), senderUserId,
                // 保存正文摘要、状态、追踪号、token 数和 JSON 元数据。
                content, contentHash, status.name(), traceId, tokenCount, metadataJson,
                // 消息创建时间采用调用方提供的业务时间。
                Timestamp.valueOf(now));
        // 更新会话版本和最近消息时间，只有仍为 ACTIVE 的会话允许追加成功。
        if (jdbc.update("""
                UPDATE ai_chat_session
                   SET last_message_at = ?, version = version + 1, updated_at = ?
                 WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                """, Timestamp.valueOf(now), Timestamp.valueOf(now), session.id()) != 1) {
            // 会话已被并发删除或状态改变时使追加失败，交由事务回滚。
            throw new IllegalStateException("Conversation session was changed while appending a message.");
        }
        // 返回与刚写入数据库一致的消息领域对象。
        return new ChatMessage(messageId, messageNo, session.id(), sequence, senderType, senderUserId,
                // 返回正文、生成状态、追踪号和与数据库一致的元数据及创建时间。
                content, status, traceId, tokenCount, metadataJson, now);
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 以 expectedStatus 作并发条件更新消息正文和状态，同时保留已准入导购快照字段。
    public boolean transitionMessage(String messageNo, ChatMessageStatus expectedStatus,
            // 转换携带新状态、正文摘要和 token 数，expectedStatus 用作并发前置条件。
            ChatMessageStatus nextStatus, String content, byte[] contentHash, int tokenCount,
            // 参数包含受控元数据和当前时间，调用方提供的期望状态用于并发保护。
            String metadataJson, LocalDateTime now) {
        // 仅在当前状态等于预期时转换；SQL 保留不可变的导购准入元数据。
        return jdbc.update("""
                UPDATE ai_chat_message
                   SET content = ?, content_hash = ?, status = ?, token_count = ?,
                       metadata_json = %s
                 WHERE message_no = ? AND status = ? AND deleted_at IS NULL
                """.formatted(TRANSITION_METADATA), content, contentHash, nextStatus.name(), tokenCount, metadataJson, metadataJson,
                // 消息号与预期状态决定更新目标，恰好更新一条才返回成功。
                messageNo, expectedStatus.name()) == 1;
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 按创建时间有界地把停滞的 PENDING/STREAMING 助手消息转为 FAILED，保留导购准入元数据。
    public int failStaleAssistantMessages(LocalDateTime createdBefore, int limit, String content,
            // 失败修复同时替换正文摘要与工作线程元数据，准入快照仍由 SQL 保留。
            byte[] contentHash, String metadataJson) {
        // 按时间及数量上限批量失败化停滞助手消息，避免一次扫描无限量更新。
        return jdbc.update("""
                UPDATE ai_chat_message
                   SET content = ?, content_hash = ?, status = 'FAILED', token_count = 0,
                       metadata_json = %s
                 WHERE sender_type = 'ASSISTANT'
                   AND status IN ('PENDING', 'STREAMING')
                   AND created_at < ? AND deleted_at IS NULL
                 ORDER BY created_at, id
                 LIMIT ?
                """.formatted(TRANSITION_METADATA), content, contentHash, metadataJson, metadataJson, Timestamp.valueOf(createdBefore), limit);
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 按会话和消息编号读取未删除的助手消息，供导购轮次持久化流程核对。
    public Optional<ChatMessage> findGuideAssistant(long sessionId,String messageNo) {
        // 只读取指定会话下未删除的目标助手消息。
        return jdbc.query("""
                SELECT id,message_no,session_id,sequence_no,sender_type,sender_user_id,content,status,
                       trace_id,token_count,metadata_json,created_at
                  FROM ai_chat_message WHERE session_id=? AND message_no=? AND sender_type='ASSISTANT' AND deleted_at IS NULL
                """,(rs,row)->new ChatMessage(rs.getLong("id"),rs.getString("message_no"),rs.getLong("session_id"),
                // 还原消息序号、发送方枚举和可空发送用户。
                rs.getInt("sequence_no"),ChatSenderType.valueOf(rs.getString("sender_type")),nullableLong(rs.getObject("sender_user_id")),
                // 读取正文、状态、追踪号与 token 计数。
                rs.getString("content"),ChatMessageStatus.valueOf(rs.getString("status")),rs.getString("trace_id"),rs.getInt("token_count"),
                // 读取元数据和创建时间，绑定会话/消息号，未命中返回空 Optional。
                rs.getString("metadata_json"),toLocalDateTime(rs.getTimestamp("created_at"))),sessionId,messageNo).stream().findFirst();
    }

    // 按数据库主键重新读取会话，返回空值表示记录不存在。
    private Optional<ChatSession> findById(long id) {
        // 按数据库主键读取会话，供新增后确认落库结果。
        return jdbc.query("""
                SELECT id, session_no, user_id, product_id, title, status, last_message_at,
                       expires_at, version, created_at, updated_at
                  FROM ai_chat_session WHERE id = ?
                """, resultSet -> resultSet.next()
                // 有结果时复用会话映射，否则返回空 Optional。
                ? Optional.of(mapSession(resultSet)) : Optional.empty(), id);
    }

    // 将数据库会话行转换为领域对象，正确保留可空归属、商品和时间字段。
    private ChatSession mapSession(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        // 将会话主键、归属、商品、状态、时间和版本按查询列还原。
        return new ChatSession(resultSet.getLong("id"), resultSet.getString("session_no"),
                // 用户 ID 与商品 ID 均可为空，保留数据库语义。
                nullableLong(resultSet.getObject("user_id")), nullableLong(resultSet.getObject("product_id")),
                // 读取标题和会话状态。
                resultSet.getString("title"), resultSet.getString("status"),
                // 最后消息时间可空，使用统一时间转换器。
                toLocalDateTime(resultSet.getTimestamp("last_message_at")),
                // 读取可空到期时间与并发版本号。
                toLocalDateTime(resultSet.getTimestamp("expires_at")), resultSet.getInt("version"),
                // 还原创建时间。
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                // 还原最后更新时间。
                toLocalDateTime(resultSet.getTimestamp("updated_at")));
    }

    // 保留 SQL NULL，否则将数据库数值转换为 Long。
    private static Long nullableLong(Object value) {
        // 保留数据库空值，否则按数值读取 long，适配 JDBC 数字实现差异。
        return value == null ? null : ((Number) value).longValue();
    }

    // 保留 SQL NULL，否则将数据库数值转换为 Integer。
    private static Integer nullableInteger(Object value) {
        // 保留数据库空值，否则按数值读取 int。
        return value == null ? null : ((Number) value).intValue();
    }

    // 聚合一条消息的基础信息和多条引用，避免 SQL 联表导致重复消息。
    private static final class MessageViewBuilder {
        // 聚合视图的公开消息编号，也作为一对多联表结果去重键。
        private final String messageNo;
        // 消息在会话中的顺序编号。
        private final int sequenceNo;
        // 消息发送方类型，区分用户与助手。
        private final ChatSenderType senderType;
        // 消息正文快照。
        private final String content;
        // 消息生成状态快照。
        private final ChatMessageStatus status;
        // 消息创建时间，用于历史展示。
        private final LocalDateTime createdAt;
        // 经严格校验后的导购计划展示投影。
        private final GuidePlanProjection guidePlan;
        // 累计同一消息的多条引用，最终一起组装返回视图。
        private final List<RagMessageCitation> citations = new ArrayList<>();

        // 建立单条消息构建器；引用后续由联表行逐条补充。
        private MessageViewBuilder(String messageNo, int sequenceNo, ChatSenderType senderType, String content,
                // 初始化消息生成状态、创建时间及已校验导购计划投影。
                ChatMessageStatus status, LocalDateTime createdAt,GuidePlanProjection guidePlan) {
            // 保存构造参数：聚合视图的公开消息编号，也作为一对多联表结果去重键。
            this.messageNo = messageNo;
            // 保存构造参数：消息在会话中的顺序编号。
            this.sequenceNo = sequenceNo;
            // 保存构造参数：消息发送方类型，区分用户与助手。
            this.senderType = senderType;
            // 保存构造参数：消息正文快照。
            this.content = content;
            // 保存构造参数：消息生成状态快照。
            this.status = status;
            // 保存构造参数：消息创建时间，用于历史展示。
            this.createdAt = createdAt;
            // 保存构造参数：经严格校验后的导购计划展示投影。
            this.guidePlan = guidePlan;
        }

        // 把聚合完成的引用、导购计划和消息字段组装成返回视图。
        private RagMessageView build() {
            // 把已去重消息和累计引用连同导购计划投影封装成展示对象。
            return new RagMessageView(messageNo, sequenceNo, senderType, content, status, createdAt, citations,guidePlan);
        }
    }

    // 将可空 JDBC 时间戳转换为业务使用的 LocalDateTime。
    private static LocalDateTime toLocalDateTime(Timestamp value) {
        // 空数据库时间仍返回空值，其余转换为 Java 日期时间。
        return value == null ? null : value.toLocalDateTime();
    }
}
