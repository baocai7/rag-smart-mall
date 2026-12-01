// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入EmbeddingClient，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingClient;
// 引入EmbeddingDimensionMismatchException，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
// 引入EmbeddingQuotaExhaustedException，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入HybridProductSearchQuery，用于限定商品混合检索的前100个候选窗口，生成分别用于BM25与向量召回的查询，最终排序和分页在融合后处理。
import com.example.smartmall.search.domain.HybridProductSearchQuery;
// 引入HybridProductSearchResult，用于商品两路融合结果和分路耗时。
import com.example.smartmall.search.domain.HybridProductSearchResult;
// 引入Degradation，提供当前搜索实现需要的Degradation类型契约。
import com.example.smartmall.search.domain.HybridProductSearchResult.Degradation;
// 引入HybridSearchRanker，用于对BM25和kNN排名做确定性的倒数排名融合，每路贡献为1/(k+排名)，并保留贡献来源供诊断。
import com.example.smartmall.search.domain.HybridSearchRanker;
// 引入ProductSearchHit，用于商品索引命中投影。
import com.example.smartmall.search.domain.ProductSearchHit;
// 引入ProductSearchIndexContract，用于商品索引的命名、代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入ProductSearchPage，用于单路商品搜索分页，BM25总数精确，kNN总数只表示有界候选窗口。
import com.example.smartmall.search.domain.ProductSearchPage;
// 引入ProductSearchStore，用于商品搜索只读端口，由适配器查询已发布别名，不提供MySQL全表扫描回退。
import com.example.smartmall.search.domain.ProductSearchStore;
// 引入ProductSearchUnavailableException，用于商品搜索不可用的固定异常，公开接口据此返回503而非假装零结果。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入ProductSearchExecutionProperties，用于绑定搜索总超时、工作线程数和队列容量，并提供默认值及合理边界。
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
// 引入哈希映射，按文档或商品标识归并结果。
import java.util.HashMap;
// 引入排序规则组合工具，固定相关度及同分顺序。
import java.util.Comparator;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;
// 引入Callable，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.Callable;
// 引入ExecutionException，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.ExecutionException;
// 引入ExecutorService，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.ExecutorService;
// 引入Future，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.Future;
// 引入TimeUnit，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.TimeUnit;
// 引入TimeoutException，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.TimeoutException;
// 引入AtomicReference，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.atomic.AtomicReference;
// 引入MDC，记录固定业务事件或跨线程传递追踪上下文。
import org.slf4j.MDC;
// 引入Qualifier，选择明确的依赖注入构造器或用途线程池。
import org.springframework.beans.factory.annotation.Qualifier;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入Propagation，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Propagation;
// 引入Transactional，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Transactional;

/** Parallel retrieval with one deadline; no database transaction, index creation or alias publication. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 在同一超时预算内并行检索商品关键词与向量候选，再做RRF融合和分页；仅向量生成失败时保留关键词结果并记录降级原因。
public class HybridProductSearchService {
    // 保存当前索引读写端口，由当前对象后续步骤读取。
    private final ProductSearchStore store;
    // 保存查询或文档向量，由当前对象后续步骤读取。
    private final EmbeddingClient embedding;
    // 保存搜索执行线程池，由当前对象后续步骤读取。
    private final ExecutorService executor;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final ProductSearchExecutionProperties properties;

    // 注入HybridProductSearchService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public HybridProductSearchService(ProductSearchStore store, EmbeddingClient embedding,
            // 明确选择当前用途的线程池，避免搜索执行与任务续租互相阻塞。
            @Qualifier("productSearchExecutor") ExecutorService executor,
            // 声明或传递properties（当前功能配置），保持调用参数与当前业务范围一致。
            ProductSearchExecutionProperties properties) {
        // 保存当前索引读写端口，供该对象后续业务步骤使用。
        this.store = store;
        // 保存查询或文档向量，供该对象后续业务步骤使用。
        this.embedding = embedding;
        // 保存搜索执行线程池，供该对象后续业务步骤使用。
        this.executor = executor;
        // 保存当前功能配置，供该对象后续业务步骤使用。
        this.properties = properties;
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 只执行关键词检索并受统一超时约束，不生成查询向量。
    public ProductSearchPage searchKeywords(ProductSearchIndexContract contract,
            // 声明或传递query（单路搜索或管理端筛选条件），保持调用参数与当前业务范围一致。
            com.example.smartmall.search.domain.ProductSearchQuery query) {
        // 在创建或访问正式商品索引前要求向量维度已经锁定。
        contract.requireProvisionable();
        // 根据是否携带向量选择关键词或kNN分路，并维持每次只使用一种召回方式的约束。
        if (!query.embedding().isEmpty()) { throw new IllegalArgumentException("Keyword mode requires text only."); }
        // 初始化待等待或取消的异步任务为null，后续仅在对应步骤得到确认后更新。
        Future<ProductSearchPage> task = null;
        // 以请求开始的单调时间加搜索总超时固定统一截止点，两路等待共享这个预算。
        long deadline = System.nanoTime() + properties.timeout().toNanos();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 提交独立检索分路到有界线程池，让关键词与语义候选共享总截止时间。
            task = submit(() -> store.search(contract, query));
            // 返回本步骤结果：只执行关键词检索并受统一超时约束，不生成查询向量。
            return await(task, deadline);
        // 保留线程中断标记并终止等待，使取消操作能向上层传播。
        } catch (InterruptedException exception) {
            // 恢复当前线程中断标记，使上游取消请求不会在异常转换时被吞掉。
            Thread.currentThread().interrupt();
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ProductSearchUnavailableException();
        // 异步任务失败或超过统一截止时间时返回搜索不可用，不伪造成功空结果。
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ProductSearchUnavailableException();
        // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
        } finally {
            // 只对已成功提交的异步任务执行取消，避免结束后仍占用检索资源。
            if (task != null) { task.cancel(true); }
        }
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 只走BM25但保留混合结果格式，返回BM25_FALLBACK及EMBEDDING_UNAVAILABLE原因。
    public HybridProductSearchResult searchKeywordOnly(ProductSearchIndexContract contract,
            // 声明或传递query（单路搜索或管理端筛选条件），保持调用参数与当前业务范围一致。
            HybridProductSearchQuery query) {
        // 记录操作开始的单调时间，用单调时钟计算统一截止时间和耗时。
        long start = System.nanoTime();
        // 取得页码或单路结果页：只执行关键词检索并受统一超时约束，不生成查询向量。
        var page = searchKeywords(contract, query.keywordCandidates());
        // 把两路候选、耗时和降级原因交给融合步骤，返回固定候选窗口内的排序结果。
        return fuse(query, new TimedPage(page, elapsed(start)),
                // 构造此步骤需要的不可变输入或输出，后续字段沿用已校验的业务值。
                new SemanticResult(null, Degradation.EMBEDDING_UNAVAILABLE, 0), elapsed(start));
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 并行运行BM25与“生成向量再kNN”两条分路，所有等待共享同一截止时间。
    public HybridProductSearchResult search(ProductSearchIndexContract contract, HybridProductSearchQuery query) {
        // 在创建或访问正式商品索引前要求向量维度已经锁定。
        contract.requireProvisionable();
        // 记录操作开始的单调时间，用单调时钟计算统一截止时间和耗时。
        long start = System.nanoTime();
        // 从请求开始的单调时间固定总截止点；分路先后完成不会延长总预算。
        long deadline = start + properties.timeout().toNanos();
        // 初始化关键词异步任务为null，后续仅在对应步骤得到确认后更新。
        Future<TimedPage> keyword = null;
        // 初始化语义异步任务为null，后续仅在对应步骤得到确认后更新。
        Future<SemanticResult> semantic = null;
        // 将AtomicReference对象作为向量生成或ES检索阶段标记。
        var semanticStage = new AtomicReference<>(SemanticStage.EMBEDDING);
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 提交独立检索分路到有界线程池，让关键词与语义候选共享总截止时间。
            keyword = submit(() -> {
                // 记录当前分路开始的单调时间，用单调时钟计算统一截止时间和耗时。
                long routeStart = System.nanoTime();
                // 返回TimedPage对象。
                return new TimedPage(store.search(contract, query.keywordCandidates()), elapsed(routeStart));
            });
            // 提交独立检索分路到有界线程池，让关键词与语义候选共享总截止时间。
            semantic = submit(() -> semanticSearch(contract, query, semanticStage));
            // 取得关键词侧候选或首个值：仅等待距统一截止时间剩余的时间，避免串行等待给每条分路重新分配完整超时。
            var first = await(keyword, deadline);
            // 保存向量侧候选或第二个值，由当前对象后续步骤读取。
            SemanticResult second;
            // 等待语义分路时只使用同一个截止点之前剩余时间。
            try { second = await(semantic, deadline); }
            // 语义超时时先区分仍在生成向量还是已经进入ES检索，只有前者允许回退。
            catch (TimeoutException exception) {
                // 只有仍处于向量生成阶段的超时才可降级；一旦已进入ES检索，超时按搜索故障处理。
                if (!semanticStage.compareAndSet(SemanticStage.EMBEDDING, SemanticStage.TIMED_OUT)) {
                    // 保留已经分类的异常供外层处理，避免将不同失败阶段错误地当作成功或降级。
                    throw exception;
                }
                // 结束或取消尚未完成的异步/心跳任务，避免请求结束后继续占用资源。
                semantic.cancel(true);
                // 将SemanticResult对象作为向量侧候选或第二个值。
                second = new SemanticResult(null, Degradation.EMBEDDING_UNAVAILABLE, elapsed(start));
            }
            // 合并已完成的关键词页与语义结果，按用户排序和分页裁剪前100个融合候选。
            return fuse(query, first, second, elapsed(start));
        // 保留线程中断标记并终止等待，使取消操作能向上层传播。
        } catch (InterruptedException exception) {
            // 恢复当前线程中断标记，使上游取消请求不会在异常转换时被吞掉。
            Thread.currentThread().interrupt();
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ProductSearchUnavailableException();
        // 异步任务失败或超过统一截止时间时返回搜索不可用，不伪造成功空结果。
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            // Neither the exception cause nor query/provider content crosses this boundary.
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ProductSearchUnavailableException();
        // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
        } finally {
            // 关键词分路若仍在运行则尝试中断，结束后也可安全重复cancel。
            if (keyword != null) { keyword.cancel(true); }
            // 语义分路也统一取消，避免调用方返回后继续占用模型或ES资源。
            if (semantic != null) { semantic.cancel(true); }
        }
    }

    // 生成并校验查询向量后执行ES近邻检索；模型故障转成降级原因，ES故障仍属于搜索失败。
    private SemanticResult semanticSearch(ProductSearchIndexContract contract, HybridProductSearchQuery query,
            // 声明或传递stage（索引任务处理阶段），保持调用参数与当前业务范围一致。
            AtomicReference<SemanticStage> stage) {
        // 记录操作开始的单调时间，用单调时钟计算统一截止时间和耗时。
        long start = System.nanoTime();
        // 保存已校验的向量召回查询，由当前对象后续步骤读取。
        com.example.smartmall.search.domain.ProductSearchQuery vectorQuery;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 调用向量服务生成文本表示；随后核对批次数量、序号和索引维度。
            var vectors = embedding.embed(List.of(query.text()));
            // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
            if (vectors == null || vectors.size() != 1 || vectors.getFirst() == null
                    || vectors.getFirst().index() != 0) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Invalid query embedding batch.");
            }
            // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
            if (vectors.getFirst().values().size() != contract.embeddingDimensions()) {
                // 返回SemanticResult对象。
                return new SemanticResult(null, Degradation.EMBEDDING_DIMENSION_MISMATCH, elapsed(start));
            }
            // 用已核验批次首项的向量构造仅含向量的召回条件，不把首项文档当作查询。
            vectorQuery = query.vectorCandidates(vectors.getFirst().values());
        // 模型额度耗尽时记录固定额度原因，按已有策略降级或停止付费处理。
        } catch (EmbeddingQuotaExhaustedException exception) {
            // 返回SemanticResult对象。
            return new SemanticResult(null, Degradation.EMBEDDING_QUOTA_EXHAUSTED, elapsed(start));
        // 模型返回维度与锁定契约不符，记录维度错误而不写入错误向量。
        } catch (EmbeddingDimensionMismatchException exception) {
            // 返回SemanticResult对象。
            return new SemanticResult(null, Degradation.EMBEDDING_DIMENSION_MISMATCH, elapsed(start));
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        } catch (RuntimeException exception) {
            // 返回SemanticResult对象。
            return new SemanticResult(null, Degradation.EMBEDDING_UNAVAILABLE, elapsed(start));
        }
        // ES failures are search failures, not embedding failures and not successful empty pages.
        // 只有仍处于向量生成阶段的超时才可降级；一旦已进入ES检索，超时按搜索故障处理。
        if (Thread.currentThread().isInterrupted()
                // 用原子阶段迁移确认未在超时线程中被取消；一旦进入VECTOR_SEARCH，ES异常不再归为模型降级。
                || !stage.compareAndSet(SemanticStage.EMBEDDING, SemanticStage.VECTOR_SEARCH)) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ProductSearchUnavailableException();
        }
        // 返回SemanticResult对象。
        return new SemanticResult(store.search(contract, vectorQuery), null, elapsed(start));
    }

    // 将BM25和kNN排名按RRF合并、稳定排序并截取有界候选。
    private HybridProductSearchResult fuse(HybridProductSearchQuery query, TimedPage keyword,
            // 声明或传递semantic（语义异步任务）、totalMillis（检索总耗时），保持调用参数与当前业务范围一致。
            SemanticResult semantic, long totalMillis) {
        // 为未提供的模型返回的向量批次使用空集合，其余值按当前规则校验或复制。
        List<ProductSearchHit> vectors = semantic.page() == null ? List.of() : semantic.page().items();
        // 取得fused：将BM25和kNN排名按RRF合并、稳定排序并截取有界候选。
        List<HybridSearchRanker.FusedHit> fused = HybridSearchRanker.fuse(ranked(keyword.page().items()),
                // 只保留命中ID与渠道原分数，转换为RRF融合的有序输入。
                ranked(vectors), HybridSearchRanker.DEFAULT_RRF_K, 100);
        // 建立按文档ID建立的命中投影表，按业务标识或字段名归并后续数据。
        Map<String, ProductSearchHit> projections = new HashMap<>();
        // 比较可选页码，允许双方同时为空，其余情况必须是相同整数。
        keyword.page().items().forEach(hit -> projections.put(hit.productId(), hit));
        // 传递商品标识，用于当前结果组装或下一步核验。
        vectors.forEach(hit -> projections.merge(hit.productId(), hit,
                // 同一商品两路投影版本不同时，优先保留版本较新的展示提示。
                (first, second) -> first.version() >= second.version() ? first : second));
        // 取得分页偏移：比较可选页码，允许双方同时为空，其余情况必须是相同整数。
        int offset = (query.page() - 1) * query.pageSize();
        // 将Comparator作为relevance。
        Comparator<HybridProductSearchResult.Hit> relevance = Comparator
                // 先按RRF分数降序，再以商品ID固定同分顺序。
                .comparingDouble(HybridProductSearchResult.Hit::rrfScore).reversed()
                // 组合确定性的排序规则，同分时使用业务标识保证重复查询顺序稳定。
                .thenComparing(hit -> hit.product().productId());
        // 按服务端枚举选择固定策略，避免用户输入直接成为排序或执行表达式。
        Comparator<HybridProductSearchResult.Hit> ordering = switch (query.sort()) {
            // 按相关度从高到低排序，同分用标识稳定顺序。
            case RELEVANCE -> relevance;
            // 按最低SKU价格升序，同价继续按相关度排序。
            case PRICE_ASC -> Comparator.comparing((HybridProductSearchResult.Hit hit) -> hit.product().priceMin())
                    // 组合确定性的排序规则，同分时使用业务标识保证重复查询顺序稳定。
                    .thenComparing(relevance);
            // 按最低SKU价格降序，同价继续按相关度排序。
            case PRICE_DESC -> Comparator.comparing((HybridProductSearchResult.Hit hit) -> hit.product().priceMin())
                    // 价格降序与相关度同分规则组合；价格排序在两路融合后执行。
                    .reversed().thenComparing(relevance);
        };
        // 计算结果列表：按当前业务规则转换并收集候选，保持排名和窗口边界。
        var items = fused.stream()
                // 从当前候选提取检索文档标识并转换为下一步需要的模型。
                .map(hit -> new HybridProductSearchResult.Hit(projections.get(hit.documentId()),
                        // 传递倒数排名融合分数、各渠道排名贡献，用于当前结果组装或下一步核验。
                        hit.rrfScore(), hit.contributions()))
                // 按RRF相关度及固定同分规则排序，再按请求的窗口截取结果。
                .sorted(ordering).skip(offset).limit(query.pageSize()).toList();
        // 返回商品两路融合结果和分路耗时对象。
        return new HybridProductSearchResult(items, fused.size(), keyword.page().total(), query.page(),
                // 传递每页条数、模型召回降级原因，用于当前结果组装或下一步核验。
                query.pageSize(), semantic.degradation() == null ? HybridProductSearchResult.Mode.HYBRID
                        // 有模型降级原因时实际模式为BM25_FALLBACK，否则为HYBRID。
                        : HybridProductSearchResult.Mode.BM25_FALLBACK,
                // 传递模型召回降级原因、耗时毫秒数，用于当前结果组装或下一步核验。
                semantic.degradation(), keyword.millis(), semantic.millis(), totalMillis);
    }

    // 只保留命中ID与渠道原分数，转换为RRF融合的有序输入。
    private List<HybridSearchRanker.RankedHit> ranked(List<ProductSearchHit> hits) {
        // 按当前已校验字段构造RankedHit，交给调用方使用。
        return hits.stream().map(hit -> new HybridSearchRanker.RankedHit(hit.productId(), hit.score())).toList();
    }

    // 将当前日志追踪上下文复制到搜索线程，并在任务结束后恢复该线程原有上下文。
    private <T> Future<T> submit(Callable<T> operation) {
        // 复制调用方日志追踪上下文，跨线程执行后可以准确恢复。
        var callerContext = MDC.getCopyOfContextMap();
        // 返回本步骤结果：将当前日志追踪上下文复制到搜索线程，并在任务结束后恢复该线程原有上下文。
        return executor.submit(() -> {
            // 复制当前线程原有日志追踪上下文，跨线程执行后可以准确恢复。
            var previous = MDC.getCopyOfContextMap();
            // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
            try {
                // 向工作线程设置调用方追踪上下文；无上下文时清空，结束时按原值恢复。
                if (callerContext == null) { MDC.clear(); } else { MDC.setContextMap(callerContext); }
                // 返回本步骤结果：将当前日志追踪上下文复制到搜索线程，并在任务结束后恢复该线程原有上下文。
                return operation.call();
            // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
            } finally {
                // 向工作线程设置调用方追踪上下文；无上下文时清空，结束时按原值恢复。
                if (previous == null) { MDC.clear(); } else { MDC.setContextMap(previous); }
            }
        });
    }

    // 仅等待距统一截止时间剩余的时间，避免串行等待给每条分路重新分配完整超时。
    private <T> T await(Future<T> future, long deadline)
            // 明确向调用方传播执行失败、中断或超时，由外层统一取消分路并转换安全错误。
            throws ExecutionException, InterruptedException, TimeoutException {
        // 记录截止前剩余等待时间，用单调时钟计算统一截止时间和耗时。
        long remaining = deadline - System.nanoTime();
        // 统一截止时间已到，立即抛超时而不是再分配一次完整等待时间。
        if (remaining <= 0) { throw new TimeoutException(); }
        // 返回本步骤结果：仅等待距统一截止时间剩余的时间，避免串行等待给每条分路重新分配完整超时。
        return future.get(remaining, TimeUnit.NANOSECONDS);
    }

    // 把单调时钟差值换算成毫秒，用于响应诊断和遥测。
    private static long elapsed(long start) {
        // 返回单调时钟计算的耗时，避免系统时间调整影响持续时间。
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }

    // 为单路召回页保留该分路实际耗时。
    private record TimedPage(ProductSearchPage page, long millis) { }
    // 保存可选向量召回页、模型降级原因和分路耗时。
    private record SemanticResult(ProductSearchPage page, Degradation degradation, long millis) { }
    // 固定枚举含义：EMBEDDING：正在生成查询向量；VECTOR_SEARCH：已进入ES近邻查询；TIMED_OUT：截止时间已到。
    private enum SemanticStage { EMBEDDING, VECTOR_SEARCH, TIMED_OUT }
}
