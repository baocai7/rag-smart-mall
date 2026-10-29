package com.example.smartmall.admin.infrastructure;

import com.example.smartmall.admin.domain.AlertEvent;
import com.example.smartmall.admin.domain.AlertEventRepository;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAlertEventRepository implements AlertEventRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public JdbcAlertEventRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String findAuthorizedRole(long actorId) {
        // Select only roles that actually grant this permission, never cached/JWT role claims.
        List<String> roles = jdbc.queryForList("""
                SELECT DISTINCT r.role_code
                  FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='alert:manage'
                 WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL
                 ORDER BY CASE WHEN r.role_code='PLATFORM_ADMIN' THEN 0 ELSE 1 END,r.role_code
                 LIMIT 1
                """, new MapSqlParameterSource("actor", actorId), String.class);
        return roles.stream().findFirst().orElse(null);
    }

    @Override
    public List<AlertEvent> find(String status, String severity, String component, int limit) {
        StringBuilder sql = new StringBuilder("SELECT id,alert_code,severity,component,status,metric_value,threshold_value,trace_id,summary,acknowledged_by,acknowledged_at,closed_at,created_at FROM ops_alert_event WHERE 1=1");
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("limit", limit);
        filter(sql, params, "status", status);
        filter(sql, params, "severity", severity);
        filter(sql, params, "component", component);
        sql.append(" ORDER BY created_at DESC,id DESC LIMIT :limit");
        return jdbc.query(sql.toString(), params, (rs, row) -> new AlertEvent(
                rs.getLong("id"), rs.getString("alert_code"), rs.getString("severity"),
                rs.getString("component"), rs.getString("status"), rs.getBigDecimal("metric_value"),
                rs.getBigDecimal("threshold_value"), rs.getString("trace_id"), rs.getString("summary"),
                rs.getObject("acknowledged_by", Long.class),
                rs.getTimestamp("acknowledged_at") == null ? null : rs.getTimestamp("acknowledged_at").toLocalDateTime(),
                rs.getTimestamp("closed_at") == null ? null : rs.getTimestamp("closed_at").toLocalDateTime(),
                rs.getTimestamp("created_at").toLocalDateTime()));
    }

    @Override
    public AlertEvent findById(long id) {
        List<AlertEvent> events = jdbc.query("SELECT id,alert_code,severity,component,status,metric_value,threshold_value,trace_id,summary,acknowledged_by,acknowledged_at,closed_at,created_at FROM ops_alert_event WHERE id=:id",
                new MapSqlParameterSource("id", id), (rs, row) -> new AlertEvent(
                        rs.getLong("id"), rs.getString("alert_code"), rs.getString("severity"),
                        rs.getString("component"), rs.getString("status"), rs.getBigDecimal("metric_value"),
                        rs.getBigDecimal("threshold_value"), rs.getString("trace_id"), rs.getString("summary"),
                        rs.getObject("acknowledged_by", Long.class),
                        rs.getTimestamp("acknowledged_at") == null ? null : rs.getTimestamp("acknowledged_at").toLocalDateTime(),
                        rs.getTimestamp("closed_at") == null ? null : rs.getTimestamp("closed_at").toLocalDateTime(),
                        rs.getTimestamp("created_at").toLocalDateTime()));
        return events.stream().findFirst().orElse(null);
    }

    @Override
    public boolean acknowledge(long id, long actorId) {
        return jdbc.update("UPDATE ops_alert_event SET status='ACKNOWLEDGED',acknowledged_by=:actor,acknowledged_at=CURRENT_TIMESTAMP(3) WHERE id=:id AND status='OPEN'",
                new MapSqlParameterSource().addValue("id", id).addValue("actor", actorId)) == 1;
    }

    @Override
    public boolean close(long id) {
        return jdbc.update("UPDATE ops_alert_event SET status='CLOSED',closed_at=CURRENT_TIMESTAMP(3) WHERE id=:id AND status='ACKNOWLEDGED'",
                new MapSqlParameterSource("id", id)) == 1;
    }

    @Override
    public void appendAudit(long actorId, String roleCode, String traceId, String action, long alertId) {
        jdbc.update("INSERT INTO sys_audit_log (id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json) VALUES (:id,:trace,:actor,:role,:action,'ALERT_EVENT',:target,'SUCCESS',NULL,:after)",
                new MapSqlParameterSource().addValue("id", com.baomidou.mybatisplus.core.toolkit.IdWorker.getId())
                        .addValue("trace", traceId).addValue("actor", actorId).addValue("role", roleCode)
                        .addValue("action", action).addValue("target", Long.toUnsignedString(alertId))
                        .addValue("after", "{\"status\":\"" + ("ALERT_ACKNOWLEDGED".equals(action) ? "ACKNOWLEDGED" : "CLOSED") + "\"}"));
    }

    private void filter(StringBuilder sql, MapSqlParameterSource params, String column, String value) {
        if (value != null) {
            sql.append(" AND ").append(column).append(" = :").append(column);
            params.addValue(column, value);
        }
    }
}
