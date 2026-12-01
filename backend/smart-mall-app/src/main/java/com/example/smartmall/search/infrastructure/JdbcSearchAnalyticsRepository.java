// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入SearchAnalyticsEntry，用于管理端可读的单次搜索统计摘要，仅包含查询指纹而不包含原始搜索文本。
import com.example.smartmall.search.domain.SearchAnalyticsEntry;
// 引入SearchAnalyticsPage，用于搜索统计日志的不可变分页结果。
import com.example.smartmall.search.domain.SearchAnalyticsPage;
// 引入SearchAnalyticsQuery，用于按时间区间、查询指纹、结果类型及检索模式筛选搜索统计日志。
import com.example.smartmall.search.domain.SearchAnalyticsQuery;
// 引入SearchAnalyticsRepository，用于搜索日志查询及当前管理权限核验的存储端口。
import com.example.smartmall.search.domain.SearchAnalyticsRepository;
// 引入Timestamp，按JDBC类型读取/绑定SQL数据。
import java.sql.Timestamp;
// 引入可追加列表，逐项组装候选、批次或条件。
import java.util.ArrayList;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入JdbcTemplate，通过参数化JDBC访问数据库。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 将管理端筛选条件绑定为SQL参数，查询搜索日志总数及按创建时间倒序的分页数据。
public class JdbcSearchAnalyticsRepository implements SearchAnalyticsRepository {
    // 保存参数化SQL执行器，由当前对象后续步骤读取。
    private final JdbcTemplate jdbc;

    // 注入JdbcSearchAnalyticsRepository所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public JdbcSearchAnalyticsRepository(JdbcTemplate jdbc) {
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
    // 应用已验证筛选条件查询总数与当前页，并返回管理端分页模型。
    public SearchAnalyticsPage findPage(SearchAnalyticsQuery query) {
        // 创建可追加的必须同时满足的过滤条件，按本步骤处理顺序收集数据。
        List<Object> filters = new ArrayList<>();
        // 计算并保存SQL筛选片段，供当前步骤的后续校验或结果组装使用。
        String where = " WHERE 1 = 1";
        // 已提供区间开始或批次起点时才执行该可选分支，不把缺省值当作有效条件。
        if (query.from() != null) {
            // 计算并保存SQL筛选片段，供当前步骤的后续校验或结果组装使用。
            where += " AND created_at >= ?";
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(Timestamp.valueOf(query.from()));
        }
        // 已提供区间结束时才执行该可选分支，不把缺省值当作有效条件。
        if (query.to() != null) {
            // 计算并保存SQL筛选片段，供当前步骤的后续校验或结果组装使用。
            where += " AND created_at <= ?";
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(Timestamp.valueOf(query.to()));
        }
        // 已提供脱敏查询指纹时才执行该可选分支，不把缺省值当作有效条件。
        if (query.queryFingerprint() != null) {
            // 计算并保存SQL筛选片段，供当前步骤的后续校验或结果组装使用。
            where += " AND normalized_query = ?";
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(query.queryFingerprint());
        }
        // 已提供本次操作结果时才执行该可选分支，不把缺省值当作有效条件。
        if (query.outcome() != null) {
            // 计算并保存SQL筛选片段，供当前步骤的后续校验或结果组装使用。
            where += " AND JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.outcome')) = ?";
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(query.outcome());
        }
        // 已提供实际检索模式时才执行该可选分支，不把缺省值当作有效条件。
        if (query.mode() != null) {
            // 计算并保存SQL筛选片段，供当前步骤的后续校验或结果组装使用。
            where += " AND JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.mode')) = ?";
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(query.mode());
        }

        // 在数据库内聚合满足筛选条件的计数或时间，避免把全量记录读入应用。
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM mall_search_log" + where,
                filters.toArray(), Long.class);
        // 创建可追加的按占位符顺序排列的SQL参数，按本步骤处理顺序收集数据。
        List<Object> arguments = new ArrayList<>(filters);
        // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
        arguments.add(query.size());
        // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
        arguments.add((long) (query.page() - 1) * query.size());
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        List<SearchAnalyticsEntry> items = jdbc.query("""
                SELECT id, normalized_query, hit_count, latency_ms, trace_id, created_at,
                       JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.outcome')) AS outcome,
                       JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.mode')) AS mode,
                       JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.total')) AS total
                  FROM mall_search_log
                """ + where + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                arguments.toArray(), (resultSet, rowNumber) -> new SearchAnalyticsEntry(
                        // 从SQL结果行读取id、normalized_query，按领域字段类型还原当前记录。
                        resultSet.getLong("id"), resultSet.getString("normalized_query"),
                        // 从SQL结果行读取outcome、mode，按领域字段类型还原当前记录。
                        resultSet.getString("outcome"), resultSet.getString("mode"),
                        // 从SQL结果行读取hit_count、total，按领域字段类型还原当前记录。
                        resultSet.getLong("hit_count"), resultSet.getLong("total"),
                        // 从SQL结果行读取latency_ms、trace_id，按领域字段类型还原当前记录。
                        resultSet.getInt("latency_ms"), resultSet.getString("trace_id"),
                        // 从SQL结果行读取created_at，按领域字段类型还原当前记录。
                        resultSet.getTimestamp("created_at").toLocalDateTime()));
        // 返回搜索统计日志的不可变分页结果对象。
        return new SearchAnalyticsPage(items, count == null ? 0 : count, query.page(), query.size());
    }
}
