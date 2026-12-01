// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入SearchAnalyticsTrendPoint，用于一天的搜索量、无结果量、降级量、不可用量与平均响应耗时。
import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
// 引入SearchAnalyticsTrendRepository，用于按日期聚合搜索统计并核验管理权限的存储端口。
import com.example.smartmall.search.domain.SearchAnalyticsTrendRepository;
// 引入Timestamp，按JDBC类型读取/绑定SQL数据。
import java.sql.Timestamp;
// 引入LocalDate，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDate;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入JdbcTemplate，通过参数化JDBC访问数据库。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 从搜索日志按日期聚合搜索、无结果、降级、不可用和平均耗时，日期上界使用次日零点排他范围。
public class JdbcSearchAnalyticsTrendRepository implements SearchAnalyticsTrendRepository {
    // 保存参数化SQL执行器，由当前对象后续步骤读取。
    private final JdbcTemplate jdbc;

    // 注入JdbcSearchAnalyticsTrendRepository所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public JdbcSearchAnalyticsTrendRepository(JdbcTemplate jdbc) {
        // 保存参数化SQL执行器，供该对象后续业务步骤使用。
        this.jdbc = jdbc;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 从SQL核验用户、角色及所需权限当前都有效。
    public boolean mayManage(long actor) {
        // 返回本步骤结果：从SQL核验用户、角色及所需权限当前都有效。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='catalog:manage'
                    WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actor));
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 按日期聚合搜索结果和耗时，范围使用起日零点到结束日次日零点。
    public List<SearchAnalyticsTrendPoint> findDailyTrends(LocalDate from, LocalDate to) {
        // 返回本步骤结果：按日期聚合搜索结果和耗时，范围使用起日零点到结束日次日零点。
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
                // 从SQL结果行读取searches，按领域字段类型还原当前记录。
                resultSet.getLong("searches"),
                // 从SQL结果行读取no_results，按领域字段类型还原当前记录。
                resultSet.getLong("no_results"),
                // 从SQL结果行读取degraded，按领域字段类型还原当前记录。
                resultSet.getLong("degraded"),
                // 从SQL结果行读取unavailable，按领域字段类型还原当前记录。
                resultSet.getLong("unavailable"),
                resultSet.getDouble("average_latency_ms")),
                Timestamp.valueOf(from.atStartOfDay()), Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
    }
}
