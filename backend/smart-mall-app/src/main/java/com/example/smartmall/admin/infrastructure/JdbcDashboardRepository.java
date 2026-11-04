package com.example.smartmall.admin.infrastructure;

import com.example.smartmall.admin.domain.DashboardMetric;
import com.example.smartmall.admin.domain.DashboardRepository;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Authorized read-model projections only; a single database round trip bounds failure latency. */
@Repository
public class JdbcDashboardRepository implements DashboardRepository {
    private final NamedParameterJdbcTemplate jdbc;
    public JdbcDashboardRepository(JdbcTemplate jdbc) { this.jdbc = new NamedParameterJdbcTemplate(jdbc); }

    @Override
    public boolean mayRead(long actor, Set<DashboardMetric> requested) {
        if (requested == null || requested.isEmpty()) return false;
        for (DashboardMetric metric : requested) {
            if (!granted(actor, metric)) return false;
        }
        return true;
    }

    @Override
    public Map<DashboardMetric, Long> counts(Set<DashboardMetric> requested, long userId, boolean allWarehouses) {
        if (requested.isEmpty()) return Map.of();
        String columns = requested.stream().sorted().map(metric -> "(" + countSql(metric, allWarehouses) + ") AS " + metric.name())
                .collect(Collectors.joining(","));
        Map<String, Object> row = jdbc.queryForMap("SELECT " + columns, new MapSqlParameterSource("userId", userId));
        Map<DashboardMetric, Long> values = new EnumMap<>(DashboardMetric.class);
        requested.forEach(metric -> values.put(metric, ((Number) row.get(metric.name())).longValue()));
        return values;
    }

    private String countSql(DashboardMetric metric, boolean allWarehouses) {
        return switch (metric) {
            case CATALOG_REVIEW, PRODUCT_INDEX_FAILURES, KNOWLEDGE_INDEX_FAILURES, PLATFORM_ALERTS, SUPPORT_ACTIVE -> DashboardTaskReadSql.count(metric);
            case FULFILLMENT_WAITING -> "SELECT COUNT(*) "+DashboardTaskReadSql.fulfillmentFromWhere(allWarehouses);
        };
    }

    private boolean granted(long actor, DashboardMetric metric) {
        return switch (metric) {
            case CATALOG_REVIEW -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage"));
            case PRODUCT_INDEX_FAILURES -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage", "index-job:manage"));
            case KNOWLEDGE_INDEX_FAILURES -> granted(actor, "PRODUCT_OPERATOR", Set.of("knowledge:manage", "index-job:manage"));
            case SUPPORT_ACTIVE -> granted(actor, "CUSTOMER_SERVICE", Set.of("cs-conversation:read"));
            case FULFILLMENT_WAITING -> granted(actor, "FULFILLMENT_OPERATOR", Set.of("fulfillment:manage"));
            case PLATFORM_ALERTS -> granted(actor, "PLATFORM_ADMIN", Set.of("health:read"));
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
