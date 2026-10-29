package com.example.smartmall.support.infrastructure;

import com.example.smartmall.support.domain.SupportConversationPage;
import com.example.smartmall.support.domain.SupportConversationQuery;
import com.example.smartmall.support.domain.SupportConversationRepository;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Selects structured operational facts only; never loads title, message text or user credentials. */
@Repository
public class JdbcSupportConversationRepository implements SupportConversationRepository {
    private static final String INTENT = """
            CASE WHEN t.route IN ('KNOWLEDGE','SEARCH','REALTIME_PRODUCT','ORDER','DELIVERY','MIXED','HUMAN')
                 THEN t.route ELSE 'UNKNOWN' END
            """;
    private static final String SATISFACTION = "CASE f.rating WHEN 1 THEN 'POSITIVE' WHEN -1 THEN 'NEGATIVE' ELSE 'UNRATED' END";
    private static final String HIT = "CASE WHEN t.id IS NULL THEN NULL WHEN t.evidence_count > 0 THEN 1 ELSE 0 END";
    private static final String TOOL_FAILURE = """
            CASE WHEN LEFT(t.error_code,4) = 'MCP_' OR EXISTS
                (SELECT 1 FROM ai_mcp_call c WHERE c.trace_pk=t.id AND c.status<>'SUCCESS') THEN 1
                 WHEN EXISTS (SELECT 1 FROM ai_mcp_call c WHERE c.trace_pk=t.id) THEN 0 ELSE NULL END
            """;
    private static final String FROM = """
            FROM ai_chat_session s
            LEFT JOIN ai_chat_message m ON m.id = (
                SELECT a.id FROM ai_chat_message a WHERE a.session_id=s.id AND a.sender_type='ASSISTANT'
                  AND a.deleted_at IS NULL ORDER BY a.sequence_no DESC, a.id DESC LIMIT 1)
            LEFT JOIN ai_trace t ON t.trace_id=m.trace_id AND t.session_id=s.id AND t.assistant_message_id=m.id
            LEFT JOIN ai_message_feedback f ON f.message_id=m.id
            """;
    private final NamedParameterJdbcTemplate jdbc;

    public JdbcSupportConversationRepository(JdbcTemplate jdbc) { this.jdbc = new NamedParameterJdbcTemplate(jdbc); }

    @Override
    public boolean canReadCurrent(long userId) {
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

    @Override
    public SupportConversationPage findPage(SupportConversationQuery query) {
        StringBuilder where = new StringBuilder(" WHERE s.deleted_at IS NULL AND s.status<>'DELETED'"
                + " AND (s.expires_at IS NULL OR s.expires_at>UTC_TIMESTAMP(3))");
        MapSqlParameterSource params = new MapSqlParameterSource();
        if (query.from() != null) { where.append(" AND s.last_message_at>=:from"); params.addValue("from", query.from()); }
        if (query.to() != null) { where.append(" AND s.last_message_at<=:to"); params.addValue("to", query.to()); }
        equal(where, params, "s.status", query.status(), "status");
        equal(where, params, INTENT, query.intent(), "intent");
        equal(where, params, SATISFACTION, query.satisfaction(), "satisfaction");
        equal(where, params, HIT, query.knowledgeHit(), "hit");
        equal(where, params, TOOL_FAILURE, query.toolFailed(), "toolFailed");
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + FROM + where, params, Long.class);
        params.addValue("limit", query.size()).addValue("offset", (long) (query.page() - 1) * query.size());
        List<SupportConversationPage.Item> items = jdbc.query("SELECT s.session_no,s.status,s.ai_paused,s.last_message_at,"
                + INTENT + " AS intent,t.status AS trace_status," + SATISFACTION + " AS satisfaction,"
                + HIT + " AS knowledge_hit," + TOOL_FAILURE + " AS tool_failed " + FROM + where
                + " ORDER BY s.last_message_at DESC,s.id DESC LIMIT :limit OFFSET :offset", params,
                (rs, row) -> new SupportConversationPage.Item(rs.getString("session_no"), rs.getString("status"),
                        rs.getBoolean("ai_paused"), rs.getTimestamp("last_message_at").toLocalDateTime(),
                        rs.getString("intent"), rs.getString("trace_status"), rs.getString("satisfaction"),
                        nullableBoolean(rs, "knowledge_hit"), nullableBoolean(rs, "tool_failed")));
        return new SupportConversationPage(items, total == null ? 0 : total, query.page(), query.size());
    }

    private Boolean nullableBoolean(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        boolean value = rs.getBoolean(column);
        return rs.wasNull() ? null : value;
    }
    private void equal(StringBuilder where, MapSqlParameterSource params, String expression, Object value, String name) {
        if (value != null) {
            where.append(" AND (").append(expression).append(")=:").append(name);
            params.addValue(name, value);
        }
    }
}
