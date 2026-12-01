// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入SearchQueryFingerprintService，提供当前搜索实现需要的SearchQueryFingerprintService类型契约。
import com.example.smartmall.auth.application.SearchQueryFingerprintService;
// 引入ProductSearchQuery，用于单路商品召回条件，校验金额、标识、分页窗口与向量合法性。
import com.example.smartmall.search.domain.ProductSearchQuery;
// 引入PublicProductSearchTelemetry，用于追加式脱敏搜索遥测，保留查询/品牌指纹、最多20条展示结果、模式、耗时与追踪信息。
import com.example.smartmall.search.domain.PublicProductSearchTelemetry;
// 引入Outcome，提供当前搜索实现需要的Outcome类型契约。
import com.example.smartmall.search.domain.PublicProductSearchTelemetry.Outcome;
// 引入PublicProductSearchTelemetryRepository，用于脱敏搜索遥测的追加存储端口。
import com.example.smartmall.search.domain.PublicProductSearchTelemetryRepository;
// 引入TraceContext，生成或获取可跨步骤关联的追踪标识。
import com.example.smartmall.shared.trace.TraceContext;
// 引入TraceIdGenerator，生成或获取可跨步骤关联的追踪标识。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入集合，用于唯一性检查或固定值白名单。
import java.util.Set;
// 引入流收集器，将命中转换为按标识索引的映射。
import java.util.stream.Collectors;
// 引入Logger，记录固定业务事件或跨线程传递追踪上下文。
import org.slf4j.Logger;
// 引入LoggerFactory，记录固定业务事件或跨线程传递追踪上下文。
import org.slf4j.LoggerFactory;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;

/** Only fingerprinted input and a bounded displayed-page snapshot cross the persistence boundary. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 尽力记录公开搜索结果、耗时和展示页快照；查询与品牌先转成指纹，记录故障不影响已经完成的搜索。
public class PublicProductSearchTelemetryRecorder {
    // 记录固定业务事件、计数与耗时，不写原始搜索文本、向量或底层异常内容。
    private static final Logger log = LoggerFactory.getLogger(PublicProductSearchTelemetryRecorder.class);
    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final PublicProductSearchTelemetryRepository repository;
    // 保存查询或地址脱敏指纹服务，由当前对象后续步骤读取。
    private final SearchQueryFingerprintService fingerprints;
    // 保存追踪标识生成器，由当前对象后续步骤读取。
    private final TraceIdGenerator traceIds;

    // 注入PublicProductSearchTelemetryRecorder所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public PublicProductSearchTelemetryRecorder(PublicProductSearchTelemetryRepository repository,
            // 声明或传递fingerprints（查询或地址脱敏指纹服务）、traceIds（追踪标识生成器），保持调用参数与当前业务范围一致。
            SearchQueryFingerprintService fingerprints, TraceIdGenerator traceIds) {
        // 保存当前业务的SQL存储端口，供该对象后续业务步骤使用。
        this.repository = repository;
        // 保存查询或地址脱敏指纹服务，供该对象后续业务步骤使用。
        this.fingerprints = fingerprints;
        // 保存追踪标识生成器，供该对象后续业务步骤使用。
        this.traceIds = traceIds;
    }

    // 以查询/品牌指纹记录实际结果、耗时与展示快照，吞掉遥测存储故障以保持搜索可用。
    public void record(ProductSearchQuery query, boolean requestedHybrid, String readAlias,
            // 声明或传递result（当前业务处理结果）、candidates（经过资格复核的候选），保持调用参数与当前业务范围一致。
            PublicProductSearchResult result, List<PublicProductSearchTelemetry.SnapshotItem> candidates,
            // 声明或传递elapsedMillis（已消耗毫秒数），保持调用参数与当前业务范围一致。
            long elapsedMillis) {
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 为未提供的displayed使用空集合，其余值按当前规则校验或复制。
            Set<String> displayed = result == null ? Set.of() : result.items().stream()
                    // 从当前候选提取当前目录商品卡片、业务标识并转换为下一步需要的模型。
                    .map(item -> item.card().id()).collect(Collectors.toSet());
            // 计算已验证目录或知识快照：按当前业务规则转换并收集候选，保持排名和窗口边界。
            List<PublicProductSearchTelemetry.SnapshotItem> snapshot = candidates.stream()
                    // 过滤缺失或不符合当前条件的数据，避免非法投影进入最终结果。
                    .filter(item -> displayed.contains(item.productId())).limit(20).toList();
            // 计算并保存本次操作结果，供当前步骤的后续校验或结果组装使用。
            Outcome outcome = result == null ? Outcome.SEARCH_UNAVAILABLE
                    : result.indexStale() ? Outcome.INDEX_STALE : result.degraded() ? Outcome.DEGRADED
                    : result.items().isEmpty() ? Outcome.NO_RESULTS : Outcome.SUCCESS;
            // 将Filters对象作为必须同时满足的过滤条件。
            var filters = new PublicProductSearchTelemetry.Filters(query.categoryId(),
                    // 传递品牌名称、价格下界、价格上界，用于当前结果组装或下一步核验。
                    fingerprints.brand(query.brandName()), query.minPrice(), query.maxPrice(),
                    // 传递仅有库存条件、服务端排序策略、页码或单路结果页、每页条数，用于当前结果组装或下一步核验。
                    query.onlyInStock(), query.sort(), query.page(), query.pageSize(), requestedHybrid);
            // 计算并保存日志追踪标识，供当前步骤的后续校验或结果组装使用。
            String traceId = TraceContext.currentTraceId()
                    // 过滤缺失或不符合当前条件的数据，避免非法投影进入最终结果。
                    .filter(value -> value.matches("[0-9A-HJKMNP-TV-Z]{26}")).orElseGet(traceIds::next);
            // 追加脱敏搜索日志，保留实际模式、结果与最多20条展示快照。
            repository.append(new PublicProductSearchTelemetry(fingerprints.query(query.text()), filters, snapshot,
                    // 计算并保存当前业务处理结果，供当前步骤的后续校验或结果组装使用。
                    outcome, result == null ? 0 : result.total(), result == null ? 0 : result.items().size(),
                    // 传递总数是否精确、索引结果是否被目录事实剔除，用于当前结果组装或下一步核验。
                    result != null && result.totalIsExact(), result != null && result.indexStale(),
                    // 计算并保存当前业务处理结果，供当前步骤的后续校验或结果组装使用。
                    result == null ? null : result.mode(), result == null ? null : result.degradationReason(), readAlias,
                    (int) Math.min(Integer.MAX_VALUE, Math.max(0, elapsedMillis)), traceId));
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        } catch (RuntimeException exception) {
            // No exception/cause: driver messages can contain bound values or credentials.
            // 只记录固定事件、业务标识和状态/耗时，避免把原始查询、向量或底层异常正文写入日志。
            log.warn("event=product_search_telemetry outcome=WRITE_FAILED");
        }
    }
}
