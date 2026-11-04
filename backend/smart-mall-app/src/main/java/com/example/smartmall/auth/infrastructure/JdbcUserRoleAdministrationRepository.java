package com.example.smartmall.auth.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcUserRoleAdministrationRepository implements UserRoleAdministrationRepository {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcUserRoleAdministrationRepository(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean mayManage(long actor) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='rbac:manage'
                    WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actor));
    }

    @Override
    public OptionalLong lockPlatformAdminRole() {
        Long roleId = jdbcTemplate.query(
                "SELECT id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN' AND status = 'ACTIVE' FOR UPDATE",
                resultSet -> resultSet.next() ? resultSet.getLong(1) : null);
        return roleId == null ? OptionalLong.empty() : OptionalLong.of(roleId);
    }

    @Override
    public Optional<ManagedUser> lockUser(long userId) {
        List<ManagedUser> rows = jdbcTemplate.query("""
                SELECT id, status FROM sys_user
                WHERE id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNum) -> new ManagedUser(
                resultSet.getLong("id"), resultSet.getString("status")), userId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public List<RoleDefinition> findActiveRoles() {
        return jdbcTemplate.query("""
                SELECT id, role_code FROM sys_role
                WHERE status = 'ACTIVE' ORDER BY role_code
                """, (resultSet, rowNum) -> new RoleDefinition(
                resultSet.getLong("id"), resultSet.getString("role_code")));
    }

    @Override
    public Set<String> findAssignedRoleCodes(long userId) {
        return Set.copyOf(jdbcTemplate.queryForList("""
                SELECT r.role_code
                FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id
                WHERE ur.user_id = ? ORDER BY r.role_code
                """, String.class, userId));
    }

    @Override
    public List<Long> lockActivePlatformAdminUsers(long platformAdminRoleId) {
        return jdbcTemplate.query("""
                SELECT u.id
                FROM sys_user_role ur JOIN sys_user u ON u.id = ur.user_id
                WHERE ur.role_id = ? AND u.status = 'ACTIVE' AND u.deleted_at IS NULL
                ORDER BY u.id FOR UPDATE
                """, (resultSet, rowNum) -> resultSet.getLong(1), platformAdminRoleId);
    }

    @Override
    public void replaceRoles(
            long userId,
            List<Long> roleIds,
            long actorUserId,
            LocalDateTime assignedAt) {
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
        for (long roleId : roleIds) {
            requireSingleRow(jdbcTemplate.update("""
                    INSERT INTO sys_user_role (user_id, role_id, assigned_by, assigned_at)
                    VALUES (?, ?, ?, ?)
                    """, userId, roleId, actorUserId, assignedAt), "user role");
        }
    }

    @Override
    public int revokeRefreshSessions(long userId, LocalDateTime revokedAt) {
        return jdbcTemplate.update("""
                UPDATE sys_auth_session
                SET status = 'REVOKED', revoked_at = ?
                WHERE user_id = ? AND status IN ('ACTIVE', 'ROTATED')
                """, revokedAt, userId);
    }

    @Override
    public void appendRoleChangeAudit(RoleChangeAudit audit) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO sys_audit_log
                  (id, trace_id, actor_user_id, actor_role_code, action_code,
                   target_type, target_id, result_code, before_json, after_json, created_at)
                VALUES
                  (?, ?, ?, ?, 'USER_ROLES_REPLACED', 'SYS_USER', ?, 'SUCCESS', ?, ?, ?)
                """, IdWorker.getId(), audit.traceId(), audit.actorUserId(), audit.actorRoleCode(),
                Long.toUnsignedString(audit.targetUserId()), auditJson(audit.beforeRoleCodes()),
                auditJson(audit.afterRoleCodes()), audit.createdAt()), "role change audit");
    }

    private String auditJson(Set<String> roleCodes) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "roleCodes", roleCodes.stream().sorted().toList()));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Role audit JSON could not be serialized", exception);
        }
    }

    private void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw new IllegalStateException("Expected one row while writing " + operation);
        }
    }
}
