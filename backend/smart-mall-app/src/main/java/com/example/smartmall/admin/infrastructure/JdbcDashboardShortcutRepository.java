package com.example.smartmall.admin.infrastructure;

import com.example.smartmall.admin.domain.DashboardShortcutRepository;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDashboardShortcutRepository implements DashboardShortcutRepository {
    private final NamedParameterJdbcTemplate jdbc;
    public JdbcDashboardShortcutRepository(JdbcTemplate jdbc) { this.jdbc = new NamedParameterJdbcTemplate(jdbc); }

    @Override
    public boolean mayRead(long actor, Set<String> codes) {
        if (codes == null || codes.isEmpty()) return false;
        for (String code : codes) {
            if (!granted(actor, code)) return false;
        }
        return true;
    }

    private boolean granted(long actor, String code) {
        return switch (code == null ? "" : code) {
            case "CATALOG_PRODUCTS" -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage"));
            case "PRODUCT_INDEX_JOBS" -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage", "index-job:manage"));
            case "KNOWLEDGE_SOURCES", "KNOWLEDGE_JOBS" -> granted(actor, "PRODUCT_OPERATOR", Set.of("knowledge:manage"));
            case "SUPPORT_CONVERSATIONS" -> granted(actor, "CUSTOMER_SERVICE", Set.of("cs-conversation:read"));
            case "FAQ_REVIEW" -> granted(actor, "CUSTOMER_SERVICE", Set.of("faq:manage"));
            case "FULFILLMENT_QUEUE" -> granted(actor, "FULFILLMENT_OPERATOR", Set.of("fulfillment:manage"));
            case "INVENTORY_ADJUSTMENTS" -> granted(actor, "FULFILLMENT_OPERATOR", Set.of("inventory:manage"));
            case "PLATFORM_HEALTH" -> granted(actor, "PLATFORM_ADMIN", Set.of("health:read"));
            case "AUDIT_LOGS" -> granted(actor, "PLATFORM_ADMIN", Set.of("audit:read"));
            case "RBAC_ASSIGNMENTS" -> granted(actor, "PLATFORM_ADMIN", Set.of("rbac:manage"));
            default -> false;
        };
    }

    private boolean granted(long actor, String role, Set<String> permissions) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code=:role
                    WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                    AND (SELECT COUNT(DISTINCT p.permission_code) FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code IN (:permissions)
                    WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL)=:needed
                """, new MapSqlParameterSource("actor", actor).addValue("role", role)
                .addValue("permissions", permissions).addValue("needed", permissions.size()), Boolean.class));
    }
}
