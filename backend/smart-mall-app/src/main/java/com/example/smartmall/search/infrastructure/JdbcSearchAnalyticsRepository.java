package com.example.smartmall.search.infrastructure;

import com.example.smartmall.search.domain.SearchAnalyticsEntry;
import com.example.smartmall.search.domain.SearchAnalyticsPage;
import com.example.smartmall.search.domain.SearchAnalyticsQuery;
import com.example.smartmall.search.domain.SearchAnalyticsRepository;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSearchAnalyticsRepository implements SearchAnalyticsRepository {
    private final JdbcTemplate jdbc;

    public JdbcSearchAnalyticsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean mayManage(long actor) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='catalog:manage'
                    WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actor));
    }

    @Override
    public SearchAnalyticsPage findPage(SearchAnalyticsQuery query) {
        List<Object> filters = new ArrayList<>();
        String where = " WHERE 1 = 1";
        if (query.from() != null) {
            where += " AND created_at >= ?";
            filters.add(Timestamp.valueOf(query.from()));
        }
        if (query.to() != null) {
            where += " AND created_at <= ?";
            filters.add(Timestamp.valueOf(query.to()));
        }
        if (query.queryFingerprint() != null) {
            where += " AND normalized_query = ?";
            filters.add(query.queryFingerprint());
        }
        if (query.outcome() != null) {
            where += " AND JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.outcome')) = ?";
            filters.add(query.outcome());
        }
        if (query.mode() != null) {
            where += " AND JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.mode')) = ?";
            filters.add(query.mode());
        }

        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM mall_search_log" + where,
                filters.toArray(), Long.class);
        List<Object> arguments = new ArrayList<>(filters);
        arguments.add(query.size());
        arguments.add((long) (query.page() - 1) * query.size());
        List<SearchAnalyticsEntry> items = jdbc.query("""
                SELECT id, normalized_query, hit_count, latency_ms, trace_id, created_at,
                       JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.outcome')) AS outcome,
                       JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.mode')) AS mode,
                       JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.total')) AS total
                  FROM mall_search_log
                """ + where + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                arguments.toArray(), (resultSet, rowNumber) -> new SearchAnalyticsEntry(
                        resultSet.getLong("id"), resultSet.getString("normalized_query"),
                        resultSet.getString("outcome"), resultSet.getString("mode"),
                        resultSet.getLong("hit_count"), resultSet.getLong("total"),
                        resultSet.getInt("latency_ms"), resultSet.getString("trace_id"),
                        resultSet.getTimestamp("created_at").toLocalDateTime()));
        return new SearchAnalyticsPage(items, count == null ? 0 : count, query.page(), query.size());
    }
}
