package com.example.smartmall.ai.infrastructure;

import com.example.smartmall.ai.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcPromptManagementRepository implements PromptManagementRepository {
    private final JdbcTemplate jdbc;

    public JdbcPromptManagementRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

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
    public List<ModelProfile> findModelProfiles(String capability, String status) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, profile_code, provider, capability, model_name, base_url_config_key,
                       embedding_dims, context_window, options_json, status, version
                FROM ai_model_profile WHERE 1=1
                """);
        List<Object> args = new ArrayList<>();
        if (capability != null) { sql.append(" AND capability = ?"); args.add(capability); }
        if (status != null) { sql.append(" AND status = ?"); args.add(status); }
        sql.append(" ORDER BY profile_code, id");
        return jdbc.query(sql.toString(), (rs, row) -> new ModelProfile(rs.getLong("id"),
                rs.getString("profile_code"), rs.getString("provider"), rs.getString("capability"),
                rs.getString("model_name"), rs.getString("base_url_config_key"),
                nullableInt(rs, "embedding_dims"), nullableInt(rs, "context_window"),
                rs.getString("options_json"), rs.getString("status"), rs.getInt("version")),
                args.toArray());
    }

    @Override
    public List<PromptTemplateSummary> findTemplates(String status) {
        String sql = """
                SELECT t.id, t.template_code, t.name, t.purpose, t.status, t.created_by,
                       av.version_no AS active_version_no
                FROM ai_prompt_template t
                LEFT JOIN ai_prompt_version av ON av.template_id = t.id AND av.status = 'ACTIVE'
                WHERE (? IS NULL OR t.status = ?)
                ORDER BY t.template_code, t.id
                """;
        return jdbc.query(sql, (rs, row) -> new PromptTemplateSummary(rs.getLong("id"),
                rs.getString("template_code"), rs.getString("name"), rs.getString("purpose"),
                rs.getString("status"), nullableInt(rs, "active_version_no"), rs.getLong("created_by")),
                status, status);
    }

    @Override
    public List<PromptVersion> findVersions(String templateCode, String status) {
        String sql = """
                SELECT v.id, v.template_id, t.template_code, v.version_no, v.content,
                       HEX(v.content_hash) AS content_hash, v.variables_schema, v.status,
                       v.created_by, v.approved_by, v.created_at, v.activated_at
                FROM ai_prompt_version v JOIN ai_prompt_template t ON t.id = v.template_id
                WHERE t.template_code = ? AND (? IS NULL OR v.status = ?)
                ORDER BY v.version_no DESC, v.id DESC
                """;
        return jdbc.query(sql, (rs, row) -> mapVersion(rs), templateCode, status, status);
    }

    @Override
    public Optional<PromptVersion> findVersion(long versionId) {
        List<PromptVersion> rows = jdbc.query("""
                SELECT v.id, v.template_id, t.template_code, v.version_no, v.content,
                       HEX(v.content_hash) AS content_hash, v.variables_schema, v.status,
                       v.created_by, v.approved_by, v.created_at, v.activated_at
                FROM ai_prompt_version v JOIN ai_prompt_template t ON t.id = v.template_id
                WHERE v.id = ?
                """, (rs, row) -> mapVersion(rs), versionId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    @Transactional
    public PromptVersion createDraft(long templateId, long versionId, int versionNo, String content,
            String contentHash, String variablesSchema, long actorId, LocalDateTime now,
            String traceId, String actorRole) {
        jdbc.queryForObject("SELECT id FROM ai_prompt_template WHERE id = ? FOR UPDATE",
                Long.class, templateId);
        Integer next = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version_no), 0) + 1 FROM ai_prompt_version WHERE template_id = ?",
                Integer.class, templateId);
        int changed = jdbc.update("""
                INSERT INTO ai_prompt_version
                    (id, template_id, version_no, content, content_hash, variables_schema,
                     status, created_by, created_at)
                VALUES (?, ?, ?, ?, UNHEX(?), CAST(? AS JSON), 'DRAFT', ?, ?)
                """, versionId, templateId, next == null ? versionNo : next, content, contentHash, variablesSchema,
                actorId, now);
        if (changed != 1) throw new IllegalStateException("Prompt draft was not created.");
        audit(versionId, traceId, actorId, actorRole, "AI_PROMPT_DRAFT_CREATED", null,
                "DRAFT", now);
        return findVersion(versionId).orElseThrow();
    }

    @Override
    @Transactional
    public PromptVersion activate(long versionId, long actorId, LocalDateTime now,
            String traceId, String actorRole) {
        PromptVersion target = findVersionForUpdate(versionId);
        if (target.status().equals("ACTIVE")) return target;
        if (!target.status().equals("DRAFT") && !target.status().equals("RETIRED")) {
            throw conflict("Only DRAFT or RETIRED prompts can be activated.");
        }
        if (target.createdBy() == actorId) {
            throw new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION,
                    "The prompt author cannot approve their own version.");
        }
        jdbc.queryForObject("SELECT id FROM ai_prompt_template WHERE id = ? FOR UPDATE",
                Long.class, target.templateId());
        jdbc.update("UPDATE ai_prompt_version SET status = 'RETIRED' WHERE template_id = ? AND status = 'ACTIVE'",
                target.templateId());
        if (jdbc.update("""
                UPDATE ai_prompt_version
                SET status = 'ACTIVE', approved_by = ?, activated_at = ?
                WHERE id = ? AND status IN ('DRAFT', 'RETIRED')
                """, actorId, now, versionId) != 1) {
            throw conflict("Prompt version changed concurrently.");
        }
        audit(versionId, traceId, actorId, actorRole, "AI_PROMPT_VERSION_ACTIVATED",
                target.status(), "ACTIVE", now);
        return findVersion(versionId).orElseThrow();
    }

    private PromptVersion findVersionForUpdate(long id) {
        List<PromptVersion> rows = jdbc.query("""
                SELECT v.id, v.template_id, t.template_code, v.version_no, v.content,
                       HEX(v.content_hash) AS content_hash, v.variables_schema, v.status,
                       v.created_by, v.approved_by, v.created_at, v.activated_at
                FROM ai_prompt_version v JOIN ai_prompt_template t ON t.id = v.template_id
                WHERE v.id = ? FOR UPDATE
                """, (rs, row) -> mapVersion(rs), id);
        if (rows.isEmpty()) throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,
                "Prompt version was not found.");
        return rows.getFirst();
    }

    private void audit(long targetId, String traceId, long actorId, String role, String action,
            String before, String after, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO sys_audit_log
                    (id, trace_id, actor_user_id, actor_role_code, action_code, target_type,
                     target_id, result_code, before_json, after_json, created_at)
                VALUES (?, ?, ?, ?, ?, 'AI_PROMPT_VERSION', ?, 'SUCCESS',
                        CASE WHEN ? IS NULL THEN NULL ELSE JSON_OBJECT('status', ?) END,
                        JSON_OBJECT('status', ?), ?)
                """, com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(), traceId, actorId,
                role, action, Long.toUnsignedString(targetId), before, before, after, now);
    }

    private PromptVersion mapVersion(ResultSet rs) throws SQLException {
        return new PromptVersion(rs.getLong("id"), rs.getLong("template_id"),
                rs.getString("template_code"), rs.getInt("version_no"), rs.getString("content"),
                rs.getString("content_hash"), rs.getString("variables_schema"), rs.getString("status"),
                rs.getLong("created_by"), nullableLong(rs, "approved_by"),
                time(rs, "created_at"), time(rs, "activated_at"));
    }

    private Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column); return rs.wasNull() ? null : value;
    }
    private Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column); return rs.wasNull() ? null : value;
    }
    private LocalDateTime time(ResultSet rs, String column) throws SQLException {
        var value = rs.getTimestamp(column); return value == null ? null : value.toLocalDateTime();
    }
    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
