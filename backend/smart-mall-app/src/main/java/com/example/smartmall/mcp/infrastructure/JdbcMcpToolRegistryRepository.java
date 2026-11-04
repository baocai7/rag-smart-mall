package com.example.smartmall.mcp.infrastructure;

import com.example.smartmall.mcp.domain.McpToolRegistryEntry;
import com.example.smartmall.mcp.domain.McpToolRegistryRepository;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcMcpToolRegistryRepository implements McpToolRegistryRepository {
    private final JdbcTemplate jdbc;

    public JdbcMcpToolRegistryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean mayManage(long actorId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='PLATFORM_ADMIN'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='config:manage'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public List<McpToolRegistryEntry> findActive(String roleCode) {
        return jdbc.query("""
                SELECT t.id, t.tool_code, t.name, t.description, t.readonly_flag, t.status,
                       v.version_no, v.input_schema, v.output_schema, v.endpoint_code,
                       v.timeout_ms, v.retry_limit, v.concurrency_limit, v.cache_ttl_seconds,
                       v.redaction_rules_json, r.role_code
                FROM ai_mcp_tool t
                JOIN ai_mcp_tool_version v ON v.tool_id = t.id AND v.status = 'ACTIVE'
                LEFT JOIN ai_mcp_tool_role tr ON tr.tool_id = t.id
                LEFT JOIN sys_role r ON r.id = tr.role_id
                WHERE t.status = 'ENABLED'
                  AND (? IS NULL OR r.role_code = ?)
                ORDER BY t.tool_code, v.version_no DESC, r.role_code
                """, (rs, row) -> new McpToolRegistryEntry(
                rs.getLong("id"), rs.getString("tool_code"), rs.getString("name"),
                rs.getString("description"), rs.getBoolean("readonly_flag"), rs.getString("status"),
                rs.getInt("version_no"), rs.getString("input_schema"), rs.getString("output_schema"),
                rs.getString("endpoint_code"), rs.getInt("timeout_ms"), rs.getInt("retry_limit"),
                rs.getInt("concurrency_limit"), rs.getInt("cache_ttl_seconds"),
                rs.getString("redaction_rules_json"), rs.getString("role_code")),
                roleCode, roleCode);
    }
}
