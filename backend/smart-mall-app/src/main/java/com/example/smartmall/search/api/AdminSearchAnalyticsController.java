// 搜索模块HTTP接口与响应模型所在包。
package com.example.smartmall.search.api;

// 引入SearchAnalyticsQueryService，用于校验时间、查询指纹、结果类型和分页条件，验证当前管理权限后读取脱敏搜索日志。
import com.example.smartmall.search.application.SearchAnalyticsQueryService;
// 引入SearchAnalyticsTrendService，用于按最多90天的闭区间查询每日搜索统计，并为没有搜索的日期补齐零值数据。
import com.example.smartmall.search.application.SearchAnalyticsTrendService;
// 引入SearchAnalyticsEntry，用于管理端可读的单次搜索统计摘要，仅包含查询指纹而不包含原始搜索文本。
import com.example.smartmall.search.domain.SearchAnalyticsEntry;
// 引入SearchAnalyticsPage，用于搜索统计日志的不可变分页结果。
import com.example.smartmall.search.domain.SearchAnalyticsPage;
// 引入SearchAnalyticsTrendPoint，用于一天的搜索量、无结果量、降级量、不可用量与平均响应耗时。
import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
// 引入ApiPaths，提供当前搜索实现需要的ApiPaths类型契约。
import com.example.smartmall.shared.api.ApiPaths;
// 引入ApiResponse，提供当前搜索实现需要的ApiResponse类型契约。
import com.example.smartmall.shared.api.ApiResponse;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入ResponseEntity，构造HTTP状态、响应封装及缓存策略。
import org.springframework.http.ResponseEntity;
// 引入PreAuthorize，提供当前搜索实现需要的PreAuthorize类型契约。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入GetMapping，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.GetMapping;
// 引入RequestMapping，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入RequestParam，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.RequestParam;
// 引入RestController，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.RestController;

// 注册JSON HTTP控制器，返回值由Spring序列化为响应体。
@RestController
// 限定本控制器的HTTP资源路径。
@RequestMapping(ApiPaths.ADMIN + "/catalog/search-analytics")
// 管理端搜索日志与每日趋势HTTP入口，把领域统计模型转换为对外响应并统一包裹。
public class AdminSearchAnalyticsController {
    // 保存当前HTTP用例应用服务，由当前对象后续步骤读取。
    private final SearchAnalyticsQueryService service;
    // 保存按天聚合搜索统计服务，由当前对象后续步骤读取。
    private final SearchAnalyticsTrendService trendService;

    // 注入AdminSearchAnalyticsController所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public AdminSearchAnalyticsController(
            // 声明或传递service（当前HTTP用例应用服务）、trendService（按天聚合搜索统计服务），保持调用参数与当前业务范围一致。
            SearchAnalyticsQueryService service, SearchAnalyticsTrendService trendService) {
        // 保存当前HTTP用例应用服务，供该对象后续业务步骤使用。
        this.service = service;
        // 保存按天聚合搜索统计服务，供该对象后续业务步骤使用。
        this.trendService = trendService;
    }

    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping("/trends")
    // 声明入口的角色或权限要求，服务层仍按当前SQL事实复核授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 返回经过管理权限检查的连续日期搜索趋势。
    public ResponseEntity<ApiResponse<List<SearchAnalyticsTrendPoint>>> dailyTrends(
            // 接收可选HTTP查询参数，由应用层按固定规则解析。
            @RequestParam String from, @RequestParam String to) {
        // 以HTTP 200返回统一成功封装，同时按当前入口禁止缓存结果。
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                // 将应用结果转换成公开响应并放入统一成功结构。
                .body(ApiResponse.ok(trendService.daily(from, to)));
    }

    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping
    // 声明入口的角色或权限要求，服务层仍按当前SQL事实复核授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 校验分页参数并查询当前权限范围内的任务或日志。
    public ResponseEntity<ApiResponse<SearchAnalyticsPageResponse>> list(
            // 接收可选HTTP查询参数区间开始或批次起点，由应用层按固定规则解析。
            @RequestParam(required = false) String from,
            // 接收可选HTTP查询参数区间结束，由应用层按固定规则解析。
            @RequestParam(required = false) String to,
            // 接收可选HTTP查询参数脱敏查询指纹，由应用层按固定规则解析。
            @RequestParam(required = false) String queryFingerprint,
            // 接收可选HTTP查询参数本次操作结果，由应用层按固定规则解析。
            @RequestParam(required = false) String outcome,
            // 接收可选HTTP查询参数实际检索模式，由应用层按固定规则解析。
            @RequestParam(required = false) String mode,
            // 接收可选HTTP查询参数页码或单路结果页，由应用层按固定规则解析。
            @RequestParam(required = false) String page,
            // 接收可选HTTP查询参数，由应用层按固定规则解析。
            @RequestParam(required = false) String size) {
        // 以HTTP 200返回统一成功封装，同时按当前入口禁止缓存结果。
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                // 将应用结果转换成公开响应并放入统一成功结构。
                .body(ApiResponse.ok(SearchAnalyticsPageResponse.from(
                // 校验分页参数并查询当前权限范围内的任务或日志。
                service.list(from, to, queryFingerprint, outcome, mode, page, size))));
    }

    // 接口输出模型，将任务或搜索领域结果转换为安全、稳定的HTTP字段。
    public record SearchAnalyticsPageResponse(
            // 声明或传递items（结果列表）、total（检索总数）、page（页码或单路结果页）、size（每页条数），保持调用参数与当前业务范围一致。
            List<SearchAnalyticsEntryResponse> items, long total, int page, int size) {
        // 把应用或领域结果转换为HTTP响应模型，标识转字符串避免前端整数精度损失。
        static SearchAnalyticsPageResponse from(SearchAnalyticsPage result) {
            // 返回SearchAnalyticsPageResponse对象。
            return new SearchAnalyticsPageResponse(result.items().stream()
                    // 把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
                    .map(SearchAnalyticsEntryResponse::from).toList(),
                    // 传递检索总数、页码或单路结果页、每页条数，用于当前结果组装或下一步核验。
                    result.total(), result.page(), result.size());
        }
    }

    // 接口输出模型，将任务或搜索领域结果转换为安全、稳定的HTTP字段。
    public record SearchAnalyticsEntryResponse(
            // 声明或传递id（业务标识）、queryFingerprint（脱敏查询指纹）、outcome（本次操作结果）、mode（实际检索模式），保持调用参数与当前业务范围一致。
            String id, String queryFingerprint, String outcome, String mode,
            // 声明或传递hitCount（展示命中条数）、total（检索总数）、latencyMs（响应耗时毫秒数）、traceId（日志追踪标识）、createdAt（创建时间），保持调用参数与当前业务范围一致。
            long hitCount, long total, int latencyMs, String traceId, LocalDateTime createdAt) {
        // 把应用或领域结果转换为HTTP响应模型，标识转字符串避免前端整数精度损失。
        static SearchAnalyticsEntryResponse from(SearchAnalyticsEntry entry) {
            // 返回SearchAnalyticsEntryResponse对象。
            return new SearchAnalyticsEntryResponse(Long.toUnsignedString(entry.id()),
                    // 传递脱敏查询指纹、本次操作结果、实际检索模式、展示命中条数，用于当前结果组装或下一步核验。
                    entry.queryFingerprint(), entry.outcome(), entry.mode(), entry.hitCount(),
                    // 传递检索总数、响应耗时毫秒数、日志追踪标识、创建时间，用于当前结果组装或下一步核验。
                    entry.total(), entry.latencyMs(), entry.traceId(), entry.createdAt());
        }
    }
}
