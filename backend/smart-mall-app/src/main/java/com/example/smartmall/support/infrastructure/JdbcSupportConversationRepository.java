// 声明 com.example.smartmall.support.infrastructure 包，归属基础设施层，实现数据库等外部适配。
package com.example.smartmall.support.infrastructure;

// 引入 SupportConversationPage，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationPage;
// 引入 SupportConversationQuery，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationQuery;
// 引入 SupportConversationRepository，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationRepository;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 MapSqlParameterSource，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
// 引入 NamedParameterJdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
// 引入 Repository，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Repository;

/** Selects structured operational facts only; never loads title, message text or user credentials. */
// 将当前数据访问适配器注册为 Spring 组件。
@Repository
// 只查询客服队列的结构化事实；关联最后一条助手消息、追踪和反馈，不加载会话标题或正文。
public class JdbcSupportConversationRepository implements SupportConversationRepository {
    // 定义 INTENT 常量，供当前实现统一引用；具体取值见初始化表达式。
    // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
    // CASE：按分支把数据库状态映射为查询字段，详细表达式见字符串。
    private static final String INTENT = """
            CASE WHEN t.route IN ('KNOWLEDGE','SEARCH','REALTIME_PRODUCT','ORDER','DELIVERY','MIXED','HUMAN')
                 THEN t.route ELSE 'UNKNOWN' END
            """;
    // 定义 SATISFACTION 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String SATISFACTION = "CASE f.rating WHEN 1 THEN 'POSITIVE' WHEN -1 THEN 'NEGATIVE' ELSE 'UNRATED' END";
    // 定义 HIT 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String HIT = "CASE WHEN t.id IS NULL THEN NULL WHEN t.evidence_count > 0 THEN 1 ELSE 0 END";
    // 定义 TOOL_FAILURE 常量，供当前实现统一引用；具体取值见初始化表达式。
    // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
    // 该语句涉及的数据表：ai_mcp_call。
    // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
    // CASE：按分支把数据库状态映射为查询字段，详细表达式见字符串。
    // WHERE：限定有效记录及参数指定的范围，详细表达式见字符串。
    private static final String TOOL_FAILURE = """
            CASE WHEN LEFT(t.error_code,4) = 'MCP_' OR EXISTS
                (SELECT 1 FROM ai_mcp_call c WHERE c.trace_pk=t.id AND c.status<>'SUCCESS') THEN 1
                 WHEN EXISTS (SELECT 1 FROM ai_mcp_call c WHERE c.trace_pk=t.id) THEN 0 ELSE NULL END
            """;
    // 定义 FROM 常量，供当前实现统一引用；具体取值见初始化表达式。
    // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
    // 该语句涉及的数据表：ai_chat_session、ai_chat_message、ai_trace、ai_message_feedback。
    // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
    // JOIN：关联相应业务表或最新记录，详细表达式见字符串。
    // WHERE：限定有效记录及参数指定的范围，详细表达式见字符串。
    // ORDER BY：指定结果顺序，详细表达式见字符串。
    // LIMIT：限制返回数量，详细表达式见字符串。
    private static final String FROM = """
            FROM ai_chat_session s
            LEFT JOIN ai_chat_message m ON m.id = (
                SELECT a.id FROM ai_chat_message a WHERE a.session_id=s.id AND a.sender_type='ASSISTANT'
                  AND a.deleted_at IS NULL ORDER BY a.sequence_no DESC, a.id DESC LIMIT 1)
            LEFT JOIN ai_trace t ON t.trace_id=m.trace_id AND t.session_id=s.id AND t.assistant_message_id=m.id
            LEFT JOIN ai_message_feedback f ON f.message_id=m.id
            """;
    // 保存数据库查询模板（NamedParameterJdbcTemplate）；由构造器或依赖注入提供。
    private final NamedParameterJdbcTemplate jdbc;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public JdbcSupportConversationRepository(JdbcTemplate jdbc) { this.jdbc = new NamedParameterJdbcTemplate(jdbc); }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 从当前数据库检查用户有效性及 cs-conversation:read 权限。
    public boolean canReadCurrent(long userId) {
        // 返回 `Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (\n SELECT 1 FROM sys_user u\n JOIN sys_user_role ur O…`，作为当前方法的处理结果。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：sys_user、sys_user_role、sys_role、sys_role_permission、sys_permission。
        // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
        // JOIN：关联相应业务表或最新记录，详细表达式见字符串。
        // WHERE：限定有效记录及参数指定的范围，详细表达式见字符串。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                  SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id
                    AND p.permission_code='cs-conversation:read'
                  WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL
                )
                """, new MapSqlParameterSource("actor",userId), Boolean.class));
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 用命名参数组合可选筛选条件，先查询总数，再按最后消息时间与 ID 倒序查询分页摘要。
    public SupportConversationPage findPage(SupportConversationQuery query) {
        // 创建筛选SQL（StringBuilder），初始化参数见当前表达式。
        StringBuilder where = new StringBuilder(" WHERE s.deleted_at IS NULL AND s.status<>'DELETED'"
                // 通过 `+ " AND (s.expires_at IS NULL OR s.expires_at>UTC_TIMESTAMP(3))")` 完成当前依赖调用或数据转换。
                + " AND (s.expires_at IS NULL OR s.expires_at>UTC_TIMESTAMP(3))");
        // 创建命名参数集合（MapSqlParameterSource），初始化参数见当前表达式。
        MapSqlParameterSource params = new MapSqlParameterSource();
        // 根据 query.from()已提供 决定是否执行此分支。
        if (query.from() != null) { where.append(" AND s.last_message_at>=:from"); params.addValue("from", query.from()); }
        // 根据 query.to()已提供 决定是否执行此分支。
        if (query.to() != null) { where.append(" AND s.last_message_at<=:to"); params.addValue("to", query.to()); }
        // 仅在筛选值存在时追加命名参数等值条件，避免把输入直接拼接为 SQL。
        equal(where, params, "s.status", query.status(), "status");
        // 仅在筛选值存在时追加命名参数等值条件，避免把输入直接拼接为 SQL。
        equal(where, params, INTENT, query.intent(), "intent");
        // 仅在筛选值存在时追加命名参数等值条件，避免把输入直接拼接为 SQL。
        equal(where, params, SATISFACTION, query.satisfaction(), "satisfaction");
        // 仅在筛选值存在时追加命名参数等值条件，避免把输入直接拼接为 SQL。
        equal(where, params, HIT, query.knowledgeHit(), "hit");
        // 仅在筛选值存在时追加命名参数等值条件，避免把输入直接拼接为 SQL。
        equal(where, params, TOOL_FAILURE, query.toolFailed(), "toolFailed");
        // 执行数据库单值查询，把结果保存到总数。
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + FROM + where, params, Long.class);
        // 绑定 SQL 命名参数，数据值独立于 SQL 语句：params.addValue("limit", query.size()).addValue("offset", (long) (query.page() - 1) * query.si…。
        params.addValue("limit", query.size()).addValue("offset", (long) (query.page() - 1) * query.size());
        // 执行数据库查询，将行映射结果保存到数据项列表。
        List<SupportConversationPage.Item> items = jdbc.query("SELECT s.session_no,s.status,s.ai_paused,s.last_message_at,"
                // 继续拼接当前表达式所需的文本或数值：+ INTENT + " AS intent,t.status AS trace_status," + SATISFACTION + " AS satisfaction,"。
                + INTENT + " AS intent,t.status AS trace_status," + SATISFACTION + " AS satisfaction,"
                // 继续拼接当前表达式所需的文本或数值：+ HIT + " AS knowledge_hit," + TOOL_FAILURE + " AS tool_failed " + FROM + where。
                + HIT + " AS knowledge_hit," + TOOL_FAILURE + " AS tool_failed " + FROM + where
                // 继续拼接当前表达式所需的文本或数值：+ " ORDER BY s.last_message_at DESC,s.id DESC LIMIT :limit OFFSET :offset", params,。
                + " ORDER BY s.last_message_at DESC,s.id DESC LIMIT :limit OFFSET :offset", params,
                // 通过 `(rs, row) -> new SupportConversationPage.Item(rs.getString("session_no"), rs.getString("status"),` 完成当前依赖调用或数据转换。
                (rs, row) -> new SupportConversationPage.Item(rs.getString("session_no"), rs.getString("status"),
                        // 通过 `rs.getBoolean("ai_paused"), rs.getTimestamp("last_message_at").toLocalDateTime(),` 完成当前依赖调用或数据转换。
                        rs.getBoolean("ai_paused"), rs.getTimestamp("last_message_at").toLocalDateTime(),
                        // 通过 `rs.getString("intent"), rs.getString("trace_status"), rs.getString("satisfaction"),` 完成当前依赖调用或数据转换。
                        rs.getString("intent"), rs.getString("trace_status"), rs.getString("satisfaction"),
                        // 读取数据库可空布尔列，通过 wasNull 区分 SQL NULL 与 false。
                        nullableBoolean(rs, "knowledge_hit"), nullableBoolean(rs, "tool_failed")));
        // 创建并返回 SupportConversationPage 结果，字段值由当前表达式给出。
        return new SupportConversationPage(items, total == null ? 0 : total, query.page(), query.size());
    }

    // 读取数据库可空布尔列，通过 wasNull 区分 SQL NULL 与 false。
    private Boolean nullableBoolean(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        // 计算值（boolean）：`rs.getBoolean(column)`。
        boolean value = rs.getBoolean(column);
        // 返回 `rs.wasNull() ? null : value`，作为当前方法的处理结果。
        return rs.wasNull() ? null : value;
    }
    // 仅在筛选值存在时追加命名参数等值条件，避免把输入直接拼接为 SQL。
    private void equal(StringBuilder where, MapSqlParameterSource params, String expression, Object value, String name) {
        // 根据 值已提供 决定是否执行此分支。
        if (value != null) {
            // 追加文本或查询条件：where.append(" AND (").append(expression).append(")=:").append(name)。
            where.append(" AND (").append(expression).append(")=:").append(name);
            // 绑定 SQL 命名参数，数据值独立于 SQL 语句：params.addValue(name, value)。
            params.addValue(name, value);
        }
    }
}
