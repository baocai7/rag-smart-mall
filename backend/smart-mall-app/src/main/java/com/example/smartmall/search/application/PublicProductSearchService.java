// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入PublicProductCard，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.PublicProductCard;
// 引入PublicProductCardQueryService，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.PublicProductCardQueryService;
// 引入HybridProductSearchQuery，用于限定商品混合检索的前100个候选窗口，生成分别用于BM25与向量召回的查询，最终排序和分页在融合后处理。
import com.example.smartmall.search.domain.HybridProductSearchQuery;
// 引入ProductSearchHit，用于商品索引命中投影。
import com.example.smartmall.search.domain.ProductSearchHit;
// 引入ProductSearchQuery，用于单路商品召回条件，校验金额、标识、分页窗口与向量合法性。
import com.example.smartmall.search.domain.ProductSearchQuery;
// 引入ProductSearchSort，用于服务端限定的商品排序策略，外部字符串不能直接成为ES字段名或表达式。
import com.example.smartmall.search.domain.ProductSearchSort;
// 引入ProductSearchUnavailableException，用于商品搜索不可用的固定异常，公开接口据此返回503而非假装零结果。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入PublicSearchRateLimiter，用于匿名商品搜索的客户端准入限流端口。
import com.example.smartmall.search.domain.PublicSearchRateLimiter;
// 引入PublicProductSearchTelemetry，用于追加式脱敏搜索遥测，保留查询/品牌指纹、最多20条展示结果、模式、耗时与追踪信息。
import com.example.smartmall.search.domain.PublicProductSearchTelemetry;
// 引入ProductSearchIndexProvisioner，用于创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入PublicProductSearchProperties，用于绑定公开搜索混合模式开关与固定时间窗限流参数，并校验请求数和窗口范围。
import com.example.smartmall.search.infrastructure.PublicProductSearchProperties;
// 引入ApiException，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.ApiException;
// 引入ErrorCode，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.ErrorCode;
// 引入BigDecimal，精确表示金额或检查无符号ID范围。
import java.math.BigDecimal;
// 引入可追加列表，逐项组装候选、批次或条件。
import java.util.ArrayList;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入Locale，提供集合、白名单、标识或基础数据工具。
import java.util.Locale;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;
// 引入函数式映射契约，传递投影构造逻辑。
import java.util.function.Function;
// 引入流收集器，将命中转换为按标识索引的映射。
import java.util.stream.Collectors;
// 引入Logger，记录固定业务事件或跨线程传递追踪上下文。
import org.slf4j.Logger;
// 引入LoggerFactory，记录固定业务事件或跨线程传递追踪上下文。
import org.slf4j.LoggerFactory;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入Propagation，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Propagation;
// 引入Transactional，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 公开商品搜索入口：验证参数、按客户端限流、选择BM25或混合检索，再从目录补齐当前商品卡片并记录脱敏搜索遥测。
public class PublicProductSearchService {
    // 记录固定业务事件、计数与耗时，不写原始搜索文本、向量或底层异常内容。
    private static final Logger log = LoggerFactory.getLogger(PublicProductSearchService.class);
    // 保存并行检索服务，由当前对象后续步骤读取。
    private final HybridProductSearchService retrieval;
    // 保存商品索引契约提供者，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner contracts;
    // 保存当前目录商品卡片查询服务，由当前对象后续步骤读取。
    private final PublicProductCardQueryService cards;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final PublicProductSearchProperties properties;
    // 保存公开搜索限流器，由当前对象后续步骤读取。
    private final PublicSearchRateLimiter rateLimiter;
    // 保存脱敏搜索遥测，由当前对象后续步骤读取。
    private final PublicProductSearchTelemetryRecorder telemetry;

    // 注入PublicProductSearchService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public PublicProductSearchService(HybridProductSearchService retrieval, ProductSearchIndexProvisioner contracts,
            // 声明或传递cards（当前目录商品卡片查询服务）、properties（当前功能配置），保持调用参数与当前业务范围一致。
            PublicProductCardQueryService cards, PublicProductSearchProperties properties,
            // 声明或传递rateLimiter（公开搜索限流器）、telemetry（脱敏搜索遥测），保持调用参数与当前业务范围一致。
            PublicSearchRateLimiter rateLimiter, PublicProductSearchTelemetryRecorder telemetry) {
        // 保存并行检索服务，供该对象后续业务步骤使用。
        this.retrieval = retrieval;
        // 保存商品索引契约提供者，供该对象后续业务步骤使用。
        this.contracts = contracts;
        // 保存当前目录商品卡片查询服务，供该对象后续业务步骤使用。
        this.cards = cards;
        // 保存当前功能配置，供该对象后续业务步骤使用。
        this.properties = properties;
        // 保存公开搜索限流器，供该对象后续业务步骤使用。
        this.rateLimiter = rateLimiter;
        // 保存脱敏搜索遥测，供该对象后续业务步骤使用。
        this.telemetry = telemetry;
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 先验证输入和限流，再按模式检索；按召回顺序补齐当前目录卡片，并标记失效命中及记录脱敏遥测。
    public PublicProductSearchResult search(PublicProductSearchCriteria criteria, String clientAddress) {
        // 取得validated：解析公开搜索模式、金额、分页及库存条件，构建领域查询并检查混合候选窗口。
        Validated validated = validate(criteria);
        // 以客户端地址指纹参与固定窗口限流，超限抛出带等待秒数的错误。
        rateLimiter.checkAllowed(clientAddress);
        // 记录操作开始的单调时间，用单调时钟计算统一截止时间和耗时。
        long start = System.nanoTime();
        // 初始化已发布读别名为null，后续仅在对应步骤得到确认后更新。
        String readAlias = null;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var contract = contracts.configuredContract(); // No provisioning/publishing on a public read.
            // 取得已发布读别名：推导此部署命名空间唯一的搜索读别名。
            readAlias = contract.readAlias();
            // 保存检索命中列表，由当前对象后续步骤读取。
            List<ProductSearchHit> hits;
            // 创建可追加的已验证目录或知识快照，按本步骤处理顺序收集数据。
            List<PublicProductSearchTelemetry.SnapshotItem> snapshot = new ArrayList<>();
            // 保存检索总数，由当前对象后续步骤读取。
            long total;
            // 保存当前总数是否精确，由当前对象后续步骤读取。
            boolean exact;
            // 保存是否还有下一页，由当前对象后续步骤读取。
            boolean hasNext;
            // 保存实际检索模式，由当前对象后续步骤读取。
            String mode;
            // 初始化固定降级或保护原因为null，后续仅在对应步骤得到确认后更新。
            String reason = null;
            // 核验是否使用混合检索之间的约束，条件不满足时按当前分支拒绝或处理。
            if (validated.hybrid()) {
                // 取得单路搜索或管理端筛选条件：使用服务端构造的条件片段和绑定参数读取清理任务。
                var query = validated.query();
                // 将限定商品混合检索的前100个候选窗口对象作为hybridQuery。
                var hybridQuery = new HybridProductSearchQuery(query.text(), query.categoryId(), null,
                        // 传递价格下界、价格上界、仅有库存条件、页码或单路结果页、每页条数，用于当前结果组装或下一步核验。
                        query.minPrice(), query.maxPrice(), query.onlyInStock(), query.page(), query.pageSize(),
                        // 传递服务端排序策略、品牌名称，用于当前结果组装或下一步核验。
                        query.sort(), query.brandName());
                // 计算并保存当前业务处理结果，供当前步骤的后续校验或结果组装使用。
                var result = properties.hybridEnabled() ? retrieval.search(contract, hybridQuery)
                        : retrieval.searchKeywordOnly(contract, hybridQuery);
                // 计算检索命中列表：从当前候选提取结果列表并转换为下一步需要的模型。
                hits = result.items().stream().map(hit -> hit.product()).toList();
                // 将融合窗口候选总数作为检索总数。
                total = result.candidateTotal();
                // 取得当前总数是否精确：声明融合结果仅覆盖有界候选窗口，因此不能当成全目录精确总数。
                exact = result.totalIsExact();
                // 取得是否还有下一页：根据页码、每页条数与当前结果总数判断是否还有下一页。
                hasNext = result.hasNext();
                // 计算并保存实际检索模式，供当前步骤的后续校验或结果组装使用。
                mode = result.mode().name();
                // 计算并保存固定降级或保护原因，供当前步骤的后续校验或结果组装使用。
                reason = result.degradation() == null ? null : result.degradation().name();
                // 按原有顺序逐项处理，保留批次对应关系或从1开始的排名。
                for (int i = 0; i < result.items().size(); i++) {
                    // 根据当前标识或批次位置取得hit，供资格或一致性核验。
                    var hit = result.items().get(i);
                    // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
                    snapshot.add(new PublicProductSearchTelemetry.SnapshotItem(hit.product().productId(),
                            // 传递页码或单路结果页、每页条数、倒数排名融合分数，用于当前结果组装或下一步核验。
                            (query.page() - 1) * query.pageSize() + i + 1, hit.rrfScore(),
                            // 传递商品或索引版本，用于当前结果组装或下一步核验。
                            PublicProductSearchTelemetry.ScoreType.RRF, mode, hit.product().version()));
                }
            // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
            } else {
                // 取得当前业务处理结果：只执行关键词检索并受统一超时约束，不生成查询向量。
                var result = retrieval.searchKeywords(contract, validated.query());
                // 取得检索命中列表：按商品游标读取有界重建清单，可只读取尚未确认的条目。
                hits = result.items();
                // 将检索总数作为检索总数。
                total = result.total();
                // 取得当前总数是否精确：声明融合结果仅覆盖有界候选窗口，因此不能当成全目录精确总数。
                exact = result.totalIsExact();
                // 取得是否还有下一页：根据页码、每页条数与当前结果总数判断是否还有下一页。
                hasNext = result.hasNext();
                // 计算并保存实际检索模式，供当前步骤的后续校验或结果组装使用。
                mode = "BM25";
                // 按原有顺序逐项处理，保留批次对应关系或从1开始的排名。
                for (int i = 0; i < hits.size(); i++) {
                    // 根据当前标识或批次位置取得hit，供资格或一致性核验。
                    var hit = hits.get(i);
                    // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
                    snapshot.add(new PublicProductSearchTelemetry.SnapshotItem(hit.productId(),
                            // 使用服务端构造的条件片段和绑定参数读取清理任务。
                            validated.query().offset() + i + 1, hit.score(),
                            // 传递商品或索引版本，用于当前结果组装或下一步核验。
                            PublicProductSearchTelemetry.ScoreType.BM25, mode, hit.version()));
                }
            }
            // 计算按商品ID建立的当前目录卡片表：按当前业务规则转换并收集候选，保持排名和窗口边界。
            Map<String, PublicProductCard> indexedCards = cards.findByIds(hits.stream()
                    // 从当前候选提取商品标识并转换为下一步需要的模型。
                    .map(hit -> Long.parseLong(hit.productId())).toList()).stream()
                    // 按商品或文档标识建立映射，后续按原召回顺序补齐当前业务投影。
                    .collect(Collectors.toMap(PublicProductCard::id, Function.identity()));
            // 创建可追加的结果列表，按本步骤处理顺序收集数据。
            List<PublicProductSearchResult.Item> items = new ArrayList<>();
            // 遍历当前召回命中，逐项处理并保持当前批次的业务约束。
            for (ProductSearchHit hit : hits) {
                // 根据当前标识或批次位置取得当前目录商品卡片，供资格或一致性核验。
                var card = indexedCards.get(hit.productId());
                // 已提供当前目录商品卡片时才执行该可选分支，不把缺省值当作有效条件。
                if (card != null) {
                    // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
                    items.add(new PublicProductSearchResult.Item(card, hit.priceMin(), hit.stockAvailable()));
                }
            }
            // 计算并保存是否剔除了失效索引命中，供当前步骤的后续校验或结果组装使用。
            boolean stale = items.size() != hits.size();
            // 将公开搜索应用结果对象作为当前业务处理结果。
            var result = new PublicProductSearchResult(items, total, exact && !stale, validated.query().page(),
                    // 使用服务端构造的条件片段和绑定参数读取清理任务。
                    validated.query().pageSize(), hasNext, mode, reason != null, reason, stale);
            // 以查询/品牌指纹记录实际结果、耗时与展示快照，吞掉遥测存储故障以保持搜索可用。
            telemetry.record(validated.query(), validated.hybrid(), readAlias, result, snapshot, elapsed(start));
            // 只记录固定事件、业务标识和状态/耗时，避免把原始查询、向量或底层异常正文写入日志。
            log.info("event=product_search mode={} outcome={} total={} returned={} elapsedMs={}", mode,
                    stale ? "INDEX_STALE" : reason == null ? "SUCCESS" : reason,
                    // 传递每页条数，用于当前结果组装或下一步核验。
                    total, items.size(), (System.nanoTime() - start) / 1_000_000);
            // 返回当前业务处理结果。
            return result;
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        } catch (RuntimeException exception) {
            // 以查询/品牌指纹记录实际结果、耗时与展示快照，吞掉遥测存储故障以保持搜索可用。
            telemetry.record(validated.query(), validated.hybrid(), readAlias, null, List.of(), elapsed(start));
            // Do not log raw query, PII, credentials, upstream exception/cause, vector or storage details.
            // 只记录固定事件、业务标识和状态/耗时，避免把原始查询、向量或底层异常正文写入日志。
            log.warn("event=product_search outcome=SEARCH_UNAVAILABLE elapsedMs={}",
                    (System.nanoTime() - start) / 1_000_000);
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ProductSearchUnavailableException();
        }
    }

    // 把单调时钟差值换算成毫秒，用于响应诊断和遥测。
    private long elapsed(long start) { return (System.nanoTime() - start) / 1_000_000; }

    // 解析公开搜索模式、金额、分页及库存条件，构建领域查询并检查混合候选窗口。
    private Validated validate(PublicProductSearchCriteria criteria) {
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 公开商品搜索只允许上架商品，禁止调用方关闭上架过滤。
            requireOnSale(criteria.onSaleOnly());
            // 计算并保存实际检索模式，供当前步骤的后续校验或结果组装使用。
            String mode = criteria.mode() == null || criteria.mode().isBlank()
                    ? properties.hybridEnabled() ? "hybrid" : "bm25"
                    : criteria.mode().trim().toLowerCase(Locale.ROOT);
            // 核验实际检索模式、是否使用混合检索之间的约束，条件不满足时按当前分支拒绝或处理。
            if (!mode.equals("bm25") && !mode.equals("hybrid")) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalArgumentException("mode must be bm25 or hybrid.");
            }
            // 将单路商品召回条件对象作为单路搜索或管理端筛选条件。
            var query = new ProductSearchQuery(criteria.q(), criteria.categoryId(), null,
                    // 解析非负且最多两位小数的价格输入，空白表示未设置价格边界。
                    price(criteria.minPrice()), price(criteria.maxPrice()), booleanValue(criteria.onlyInStock()),
                    // 解析字段为真正整数，或使用默认值解析公开搜索分页参数。
                    integer(criteria.page(), 1), integer(criteria.size(), 20), List.of(),
                    // 把公开排序字符串映射为服务端固定枚举，未知值返回参数错误。
                    ProductSearchSort.parse(criteria.sort()), criteria.brand());
            // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
            if (mode.equals("hybrid") && (long) query.page() * query.pageSize() > 100) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalArgumentException("Hybrid search is limited to its first 100 candidates.");
            }
            // 返回Validated对象。
            return new Validated(query, mode.equals("hybrid"));
        // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
        } catch (IllegalArgumentException exception) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, exception.getMessage());
        }
    }

    // 解析非负且最多两位小数的价格输入，空白表示未设置价格边界。
    private BigDecimal price(String value) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (value == null || value.isBlank()) { return null; }
        // 按服务端固定格式校验输入，禁止非规范标识或无效值进入后续查询。
        if (!value.trim().matches("[0-9]{1,10}(\\.[0-9]{1,2})?")) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Prices must be non-negative decimals with at most two fraction digits.");
        }
        // 返回BigDecimal对象。
        return new BigDecimal(value.trim());
    }

    // 解析字段为真正整数，或使用默认值解析公开搜索分页参数。
    private int integer(String value, int defaultValue) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (value == null || value.isBlank()) { return defaultValue; }
        // 按服务端固定格式校验输入，禁止非规范标识或无效值进入后续查询。
        if (!value.trim().matches("[1-9][0-9]{0,4}")) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("page and size must be positive integers within their supported ranges.");
        }
        // 返回本步骤结果：解析字段为真正整数，或使用默认值解析公开搜索分页参数。
        return Integer.parseInt(value.trim());
    }

    // 只接受true/false及0/1形式的库存条件，未提供时默认不限制库存。
    private boolean booleanValue(String value) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (value == null || value.isBlank() || "false".equalsIgnoreCase(value.trim()) || "0".equals(value.trim())) {
            // 返回否定结果。
            return false;
        }
        // 核验待校验值之间的约束，条件不满足时按当前分支拒绝或处理。
        if ("true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim())) { return true; }
        // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
        throw new IllegalArgumentException("onlyInStock must be true or false.");
    }

    // 公开商品搜索只允许上架商品，禁止调用方关闭上架过滤。
    private void requireOnSale(String value) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (value == null || value.isBlank() || "true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim())) {
            // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
            return;
        }
        // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
        throw new IllegalArgumentException("onSaleOnly can only be true for public search.");
    }

    // 已经解析并校验的公开查询与混合模式选择。
    private record Validated(ProductSearchQuery query, boolean hybrid) { }
}
