// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入 AdminSearchAnalyticsController，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.api.AdminSearchAnalyticsController;
// 引入脱敏搜索日志查询服务。
import com.example.smartmall.search.application.SearchAnalyticsQueryService;
// 引入按日搜索趋势服务。
import com.example.smartmall.search.application.SearchAnalyticsTrendService;
// 引入 SearchAnalyticsEntry，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.SearchAnalyticsEntry;
// 引入脱敏搜索日志的有界分页结果。
import com.example.smartmall.search.domain.SearchAnalyticsPage;
// 引入单日请求、空结果、降级、失败计数和平均耗时。
import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
// 引入 Method，支持测试所需的标准库操作。
import java.lang.reflect.Method;
// 引入 LocalDate 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDate;
// 引入 LocalDateTime 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDateTime;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入 Spring 的 PreAuthorize，核对配置、事务、权限或数据访问行为。
import org.springframework.security.access.prepost.PreAuthorize;

// 校验搜索分析接口的参数转发、响应映射和 catalog:manage 权限注解。
class AdminSearchAnalyticsControllerTests {
    // 把 queryService 设为 Mockito 替身，独立控制脱敏搜索日志查询服务的返回、故障和调用次数。
    private final SearchAnalyticsQueryService queryService = mock(SearchAnalyticsQueryService.class);
    // 把 trendService 设为 Mockito 替身，独立控制按日搜索趋势服务的返回、故障和调用次数。
    private final SearchAnalyticsTrendService trendService = mock(SearchAnalyticsTrendService.class);
    // 用本例的受控依赖组装 controller，测试AdminSearchAnalyticsController的实际实现。
    private final AdminSearchAnalyticsController controller =
            new AdminSearchAnalyticsController(queryService, trendService);

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 查询条件原样转给分析服务，分页响应中的无符号 ID 与脱敏字段正确映射。
    void mapsAnalyticsQueryParametersAndResponseEntries() {
        // 保存 entry：构造SearchAnalyticsEntry。
        var entry = new SearchAnalyticsEntry(Long.MIN_VALUE, "hmac:v1:" + "a".repeat(64),
                "NO_RESULTS", "BM25", 0, 0, 37, "trace-1",
                LocalDateTime.parse("2026-10-20T12:34:56"));
        // 预设读取有界历史分页返回 new SearchAnalyticsPage(List.of(entry), 1, 2, 50)，使本例进入指定业务状态。
        when(queryService.list("from", "to", "fingerprint", "outcome", "mode", "2", "50"))
                .thenReturn(new SearchAnalyticsPage(List.of(entry), 1, 2, 50));

        // 执行读取有界历史分页并保存response，后续核对真实返回字段与当前场景预期。
        var response = controller.list("from", "to", "fingerprint", "outcome", "mode", "2", "50");

        // 断言响应正文（response.getBody()）：不为空。
        assertThat(response.getBody()).isNotNull();
        // 保存 page：读取响应正文。
        var page = response.getBody().data();
        // 断言总命中数（page.total()）：等于 1。
        assertThat(page.total()).isEqualTo(1);
        // 断言页码（page.page()）：等于 2。
        assertThat(page.page()).isEqualTo(2);
        // 断言每页上限（page.size()）：等于 50。
        assertThat(page.size()).isEqualTo(50);
        // 断言结果条目（page.items()）：按顺序恰好包含 new AdminSearchAnalyticsController.SearchAnalyticsEntryResponse( Long.toUnsignedString(Long.MIN_VALUE), "hmac…。
        assertThat(page.items()).containsExactly(new AdminSearchAnalyticsController.SearchAnalyticsEntryResponse(
                Long.toUnsignedString(Long.MIN_VALUE), "hmac:v1:" + "a".repeat(64),
                "NO_RESULTS", "BM25", 0, 0, 37, "trace-1",
                LocalDateTime.parse("2026-10-20T12:34:56")));
        // 确认发生读取有界历史分页。
        verify(queryService).list("from", "to", "fingerprint", "outcome", "mode", "2", "50");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 起止日期交给趋势服务，响应保留服务返回的每日聚合点。
    void mapsDailyTrendParametersAndResponse() {
        // 构造 points：单日请求、空结果、降级、失败计数和平均耗时，数据由本用例固定。
        var points = List.of(new SearchAnalyticsTrendPoint(LocalDate.parse("2026-10-20"),
                12, 2, 1, 0, 18.5));
        // 预设校验范围并补齐每日搜索趋势返回 points，使本例进入指定业务状态。
        when(trendService.daily("2026-10-20", "2026-10-20")).thenReturn(points);

        // 保存 response：调用 controller.dailyTrends("2026-10-20", "2026-10-20")。
        var response = controller.dailyTrends("2026-10-20", "2026-10-20");

        // 断言响应正文（response.getBody()）：不为空。
        assertThat(response.getBody()).isNotNull();
        // 断言响应正文（response.getBody().data()）：与指定集合逐项一致 points。
        assertThat(response.getBody().data()).containsExactlyElementsOf(points);
        // 确认发生校验范围并补齐每日搜索趋势。
        verify(trendService).daily("2026-10-20", "2026-10-20");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 通过反射确认列表和趋势两个端点都要求 catalog:manage 权限。
    void protectsBothEndpointsWithCatalogManageAuthority() throws NoSuchMethodException {
        // 断言值（preAuthorize("dailyTrends", String.class, String.class).value()）：等于 "hasAuthority('catalog:manage')"。
        assertThat(preAuthorize("dailyTrends", String.class, String.class).value())
                .isEqualTo("hasAuthority('catalog:manage')");
        // 断言值（preAuthorize("list", String.class, String.class, String.class, String.class, String.class, Str…）：等于 "hasAuthority('catalog:manage')"。
        assertThat(preAuthorize("list", String.class, String.class, String.class, String.class,
                String.class, String.class, String.class).value())
                .isEqualTo("hasAuthority('catalog:manage')");
    }

    // 通过反射读取指定控制器方法的权限注解，核对端点授权约束。
    private PreAuthorize preAuthorize(String methodName, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        // 保存 method：Method，来自调用 AdminSearchAnalyticsController.class.getDeclaredMethod(methodName, parameterTypes)。
        Method method = AdminSearchAnalyticsController.class.getDeclaredMethod(methodName, parameterTypes);
        // 返回读取反射读取的注解得到的测试数据或业务结果。
        return method.getAnnotation(PreAuthorize.class);
    }
}
