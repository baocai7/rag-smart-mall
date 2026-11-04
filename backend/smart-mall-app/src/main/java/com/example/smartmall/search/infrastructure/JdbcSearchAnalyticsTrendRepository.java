package com.example.smartmall.search.infrastructure;

import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
import com.example.smartmall.search.domain.SearchAnalyticsTrendRepository;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSearchAnalyticsTrendRepository implements SearchAnalyticsTrendRepository {
    private final JdbcTemplate jdbc;

    public JdbcSearchAnalyticsTrendRepository(JdbcTemplate jdbc) {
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
    public List<SearchAnalyticsTrendPoint> findDailyTrends(LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT DATE(created_at) AS search_date,
                       COUNT(*) AS searches,
                       SUM(CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.outcome')) = 'NO_RESULTS'
                                THEN 1 ELSE 0 END) AS no_results,
                       SUM(CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.outcome')) IN ('DEGRADED', 'INDEX_STALE')
                                THEN 1 ELSE 0 END) AS degraded,
                       SUM(CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.outcome')) = 'SEARCH_UNAVAILABLE'
                                THEN 1 ELSE 0 END) AS unavailable,
                       AVG(latency_ms) AS average_latency_ms
                  FROM mall_search_log
                 WHERE created_at >= ? AND created_at < ?
                 GROUP BY DATE(created_at)
                 ORDER BY search_date
                """, (resultSet, rowNumber) -> new SearchAnalyticsTrendPoint(
                resultSet.getDate("search_date").toLocalDate(),
                resultSet.getLong("searches"),
                resultSet.getLong("no_results"),
                resultSet.getLong("degraded"),
                resultSet.getLong("unavailable"),
                resultSet.getDouble("average_latency_ms")),
                Timestamp.valueOf(from.atStartOfDay()), Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
    }
}
