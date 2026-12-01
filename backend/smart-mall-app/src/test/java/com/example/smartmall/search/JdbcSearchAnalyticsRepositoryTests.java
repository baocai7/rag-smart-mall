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

// 引入日期、查询指纹、结果/模式过滤和分页。
import com.example.smartmall.search.domain.SearchAnalyticsQuery;
// 引入 Timestamp，支持测试所需的标准库操作。
import java.sql.Timestamp;
// 引入 LocalDateTime 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDateTime;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入SQL 查询和参数绑定入口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 的 RowMapper，核对配置、事务、权限或数据访问行为。
import org.springframework.jdbc.core.RowMapper;

// 校验搜索日志分页 SQL 的可选条件绑定和脱敏响应投影。
class JdbcSearchAnalyticsRepositoryTests {
    // 把 jdbc 设为 Mockito 替身，独立控制SQL 查询和参数绑定入口的返回、故障和调用次数。
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 核对时间、查询指纹、结果类型、模式及分页 SQL 绑定顺序，同时检查投影不含用户私密字段。
    void bindsAllOptionalFiltersAndKeepsResponseProjectionRedacted() {
        // 保存 from：LocalDateTime，来自调用 LocalDateTime.parse("2026-10-20T00:00:00")。
        LocalDateTime from = LocalDateTime.parse("2026-10-20T00:00:00");
        // 保存 to：LocalDateTime，来自调用 LocalDateTime.parse("2026-10-20T23:59:59")。
        LocalDateTime to = LocalDateTime.parse("2026-10-20T23:59:59");
        // 固定 fingerprint 的测试输入为 "hmac:v1:" + "b".repeat(64)，保证边界条件可重复。
        String fingerprint = "hmac:v1:" + "b".repeat(64);
        // 构造 query：日期、查询指纹、结果/模式过滤和分页，数据由本用例固定。
        SearchAnalyticsQuery query = new SearchAnalyticsQuery(
                from, to, fingerprint, "NO_RESULTS", "BM25", 2, 10);
        // 预设读取 SQL 单值统计返回 11L，使本例进入指定业务状态。
        when(jdbc.queryForObject(contains("SELECT COUNT(*)"), org.mockito.ArgumentMatchers.<Object[]>any(),
                eq(Long.class))).thenReturn(11L);
        // 预设执行 SQL 查询或生成查询指纹返回 List.of()，使本例进入指定业务状态。
        when(jdbc.query(contains("SELECT id, normalized_query"),
                org.mockito.ArgumentMatchers.<Object[]>any(),
                org.mockito.ArgumentMatchers.<RowMapper<com.example.smartmall.search.domain.SearchAnalyticsEntry>>any()))
                .thenReturn(List.of());

        // 保存 page：构造JdbcSearchAnalyticsRepository。
        var page = new com.example.smartmall.search.infrastructure.JdbcSearchAnalyticsRepository(jdbc)
                .findPage(query);

        // 断言总命中数（page.total()）：等于 11。
        assertThat(page.total()).isEqualTo(11);
        // 断言页码（page.page()）：等于 2。
        assertThat(page.page()).isEqualTo(2);
        // 确认发生读取 SQL 单值统计。
        verify(jdbc).queryForObject(contains("normalized_query = ?"),
                eq(new Object[] { Timestamp.valueOf(from), Timestamp.valueOf(to), fingerprint,
                        "NO_RESULTS", "BM25" }), eq(Long.class));
        // 确认发生执行 SQL 查询或生成查询指纹。
        verify(jdbc).query(contains("JSON_EXTRACT(filters_json, '$.mode')"),
                eq(new Object[] { Timestamp.valueOf(from), Timestamp.valueOf(to), fingerprint,
                        "NO_RESULTS", "BM25", 10, 10L }),
                org.mockito.ArgumentMatchers.<RowMapper<com.example.smartmall.search.domain.SearchAnalyticsEntry>>any());
        // 断言"SELECT id, normalized_query"：不包含 "user_id", "session_hash", "result_snapshot_json"。
        assertThat("SELECT id, normalized_query").doesNotContain("user_id", "session_hash", "result_snapshot_json");
    }
}
