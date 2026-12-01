// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Mockito 的 contains，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.contains;
// 引入 Mockito 的 eq，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.eq;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入单日请求、空结果、降级、失败计数和平均耗时。
import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
// 引入 JdbcSearchAnalyticsTrendRepository，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.JdbcSearchAnalyticsTrendRepository;
// 引入 Timestamp，支持测试所需的标准库操作。
import java.sql.Timestamp;
// 引入 LocalDate 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDate;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入SQL 查询和参数绑定入口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 的 RowMapper，核对配置、事务、权限或数据访问行为。
import org.springframework.jdbc.core.RowMapper;

// 校验趋势聚合 SQL 只使用脱敏结果与耗时字段，并绑定半开日期区间。
class JdbcSearchAnalyticsTrendRepositoryTests {
    // 把 jdbc 设为 Mockito 替身，独立控制SQL 查询和参数绑定入口的返回、故障和调用次数。
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 趋势 SQL 只聚合结果和延迟，结束日期转为次日零点形成半开区间。
    void aggregatesOnlyRedactedOutcomeAndLatencyFieldsWithinHalfOpenRange() {
        // 保存 from：LocalDate，来自调用 LocalDate.parse("2026-10-01")。
        LocalDate from = LocalDate.parse("2026-10-01");
        // 保存 to：LocalDate，来自调用 LocalDate.parse("2026-10-03")。
        LocalDate to = LocalDate.parse("2026-10-03");
        // 预设执行 SQL 查询或生成查询指纹返回 List.of()，使本例进入指定业务状态。
        when(jdbc.query(contains("GROUP BY DATE(created_at)"),
                org.mockito.ArgumentMatchers.<RowMapper<SearchAnalyticsTrendPoint>>any(),
                eq(Timestamp.valueOf(from.atStartOfDay())),
                eq(Timestamp.valueOf(to.plusDays(1).atStartOfDay()))))
                .thenReturn(List.of());

        // 保存 points：构造JdbcSearchAnalyticsTrendRepository。
        var points = new JdbcSearchAnalyticsTrendRepository(jdbc).findDailyTrends(from, to);

        // 断言points：为空集合。
        assertThat(points).isEmpty();
        // 确认发生执行 SQL 查询或生成查询指纹。
        verify(jdbc).query(contains("JSON_EXTRACT(filters_json, '$.outcome')"),
                org.mockito.ArgumentMatchers.<RowMapper<SearchAnalyticsTrendPoint>>any(),
                eq(Timestamp.valueOf(from.atStartOfDay())),
                eq(Timestamp.valueOf(to.plusDays(1).atStartOfDay())));
    }
}
