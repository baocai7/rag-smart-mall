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
}
