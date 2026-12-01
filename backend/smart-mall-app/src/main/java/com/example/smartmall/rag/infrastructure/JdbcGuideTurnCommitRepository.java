// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.*;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.DeserializationFeature;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 JDBC 结果或时间类型，在数据库行和领域快照之间转换。
import java.sql.ResultSet;
// 引入 JDBC 结果或时间类型，在数据库行和领域快照之间转换。
import java.sql.SQLException;
// 引入 JDBC 结果或时间类型，在数据库行和领域快照之间转换。
import java.sql.Timestamp;
// 引入时长或日期时间类型，表达过期、超时和持久化时间。
import java.time.LocalDateTime;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.HexFormat;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.List;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.Optional;
// 引入 JDBC 模板，通过参数绑定执行关系数据库读写。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Repository;

// 注册为 Spring 数据访问适配器，参与依赖注入。
@Repository
// 保存导购轮次准入的持久化快照，并以条件更新记录其 Redis 投影结果。
public class JdbcGuideTurnCommitRepository implements GuideTurnCommitRepository {
    // JDBC 访问入口；SQL 参数均通过绑定传入。
    private final JdbcTemplate jdbc;
    // 负责缓存快照和领域对象的 JSON 转换。
    private final ObjectMapper mapper;
    // 保存 JDBC 与 JSON 映射依赖，分别用于轮次提交落库和快照编码。
    public JdbcGuideTurnCommitRepository(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc=jdbc; this.mapper=mapper; }
    // 用会话、归属摘要和 requestId 精确读取一次导购轮次提交，支持幂等查询。
    @Override public Optional<GuideTurnCommit> find(long sessionId, byte[] ownerHash, String requestId) {
        // 以会话、归属哈希和请求 ID 查询唯一提交，避免跨归属幂等命中。
        return jdbc.query("SELECT * FROM ai_guide_turn_commit WHERE session_id=? AND owner_hash=? AND request_id=?",
                // 复用严格行映射器；无记录时返回空 Optional。
                this::map, sessionId, ownerHash, requestId).stream().findFirst();
    }
    // 最多读取两条待投影提交，用于在返回唯一待处理轮次前发现多条未完成的异常状态。
    @Override public List<GuideTurnCommit> pending(long sessionId, byte[] ownerHash) {
        // One admission can be outstanding; the bounded read also detects a broken invariant.
        // 仅查询该归属的 PENDING 提交并最多取两条，便于检测唯一待处理约束。
        var rows=jdbc.query("""
                SELECT * FROM ai_guide_turn_commit
                 WHERE session_id=? AND owner_hash=? AND projection_status='PENDING' ORDER BY id LIMIT 2
                """, this::map, sessionId, ownerHash);
        // 最多只能有一个待投影准入；发现两个结果说明一致性约束已破坏。
        if (rows.size()>1) throw new IllegalStateException("Multiple pending guide admissions.");
        // 返回经唯一性检查的待投影轮次列表。
        return rows;
    }
    // 将轮次提交、请求摘要、完整槽位快照、关联消息号与过期时间写入持久化记录。
    @Override public void insert(GuideTurnCommit value, byte[] ownerHash, LocalDateTime now) {
        try {
            // 写入提交身份、请求摘要、基准修订和 JSON 快照等不可变准入事实。
            jdbc.update("""
                    INSERT INTO ai_guide_turn_commit
                      (id,session_id,owner_hash,request_id,request_hash,base_revision,snapshot_json,
                       user_message_no,assistant_message_no,projection_status,expires_at,created_at)
                    VALUES (?,?,?,?,?,?,CAST(? AS JSON),?,?,?,?,?)
                    """, value.id(), value.sessionId(), ownerHash, value.requestId(), HexFormat.of().parseHex(value.requestHash()),
                    // 保存基准修订、序列化槽位快照及用户消息号。
                    value.baseRevision(), mapper.writeValueAsString(value.snapshot()), value.userMessageNo(),
                    // 保存助手消息号、投影状态、过期时间与创建时间。
                    value.assistantMessageNo(), value.projectionStatus().name(), Timestamp.valueOf(value.expiresAt()), Timestamp.valueOf(now));
        // 快照无法编码时拒绝落库，避免写入不完整提交。
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) { throw new IllegalStateException("Cannot encode guide admission."); }
    }
    // 仅允许 PENDING 记录转入终态，条件更新失败说明投影结果已被其他执行者改变。
    @Override public void projected(long id, GuideTurnCommit.ProjectionStatus status, LocalDateTime now) {
        // 持久化投影结果必须是终态，不能借此接口写回 PENDING。
        if (status==GuideTurnCommit.ProjectionStatus.PENDING) throw new IllegalArgumentException("A terminal projection outcome is required.");
        // 只有当前仍待投影的记录才可更新，受影响行数异常时拒绝静默覆盖。
        if (jdbc.update("UPDATE ai_guide_turn_commit SET projection_status=?,projected_at=? WHERE id=? AND projection_status='PENDING'",
                // 绑定投影终态、时间和主键；仅更新到一条 PENDING 记录才算成功。
                status.name(), Timestamp.valueOf(now), id)!=1) throw new IllegalStateException("Guide projection changed.");
    }
    // 严格反序列化已提交槽位快照，并还原提交状态、关联消息与过期时间。
    private GuideTurnCommit map(ResultSet rs,int row) throws SQLException {
        try {
            // 反序列化已提交槽位快照时拒绝未知字段，避免接受不兼容内容。
            var snapshot=mapper.readerFor(GuideStateSnapshot.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    // 从 snapshot_json 还原提交时保存的导购状态。
                    .<GuideStateSnapshot>readValue(rs.getString("snapshot_json"));
            // 已提交快照必须已初始化且至少完成一轮。
            if (!snapshot.initialized() || snapshot.guideRound()<1) throw new IllegalStateException("Invalid committed guide snapshot.");
            // 还原提交身份、请求摘要、基准修订、关联消息、投影状态和过期时间。
            return new GuideTurnCommit(rs.getLong("id"),rs.getLong("session_id"),rs.getString("request_id"),
                    // 二进制请求摘要恢复为十六进制，同时读取基准修订和快照。
                    HexFormat.of().formatHex(rs.getBytes("request_hash")),rs.getString("base_revision"),snapshot,
                    // 关联同一轮次的用户消息号与助手消息号。
                    rs.getString("user_message_no"),rs.getString("assistant_message_no"),
                    // 还原投影状态枚举和准入过期时间。
                    GuideTurnCommit.ProjectionStatus.valueOf(rs.getString("projection_status")),rs.getTimestamp("expires_at").toLocalDateTime());
        // JSON 无法解析时报告持久化快照无效。
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) { throw new IllegalStateException("Invalid committed guide snapshot."); }
    }
}
