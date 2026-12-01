// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入EmbeddingClient，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingClient;
// 引入EmbeddingDimensionMismatchException，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
// 引入EmbeddingQuotaExhaustedException，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入EmbeddingVector，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入KnowledgeRetrievalScopePort，取得知识来源版本的当前发布范围。
import com.example.smartmall.knowledge.application.KnowledgeRetrievalScopePort;
// 引入KnowledgeHybridSearchQuery，用于知识混合检索的用户输入，约束查询文本及可选来源、商品标识。
import com.example.smartmall.search.domain.KnowledgeHybridSearchQuery;
// 引入KnowledgeHybridSearchResult，用于保存知识BM25与kNN候选、各路命中数、耗时和模型降级原因。
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult;
// 引入Degradation，提供当前搜索实现需要的Degradation类型契约。
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult.Degradation;
// 引入KnowledgeSearchIndexContract，用于约束知识索引命名空间、版本、向量维度与分词器，派生物理索引名和统一读别名。
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
// 引入KnowledgeSearchPage，用于单路知识召回结果，最多10条且分块ID唯一，每条命中必须来自声明的召回渠道。
import com.example.smartmall.search.domain.KnowledgeSearchPage;
// 引入KnowledgeSearchQuery，用于对已发布知识别名的一次有界召回，必须携带已验证活跃版本白名单，并在文本和向量中选择一种。
import com.example.smartmall.search.domain.KnowledgeSearchQuery;
// 引入KnowledgeSearchRetriever，用于知识检索渠道：BM25表示词项相关度召回，KNN表示向量近邻召回。
import com.example.smartmall.search.domain.KnowledgeSearchRetriever;
// 引入KnowledgeSearchStore，用于知识检索读取端口，由ES适配器返回单路候选及命中数量。
import com.example.smartmall.search.domain.KnowledgeSearchStore;
// 引入KnowledgeSearchUnavailableException，用于知识搜索依赖不可用的固定异常，避免向上层透传底层请求内容和异常详情。
import com.example.smartmall.search.domain.KnowledgeSearchUnavailableException;
// 引入ProductSearchExecutionProperties，用于绑定搜索总超时、工作线程数和队列容量，并提供默认值及合理边界。
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
// 引入KnowledgeRetrievalSettings，提供RAG引用和召回策略等跨模块只读契约。
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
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
// 引入AtomicLong，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.atomic.AtomicLong;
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

/** Runs bounded BM25 and kNN retrieval in parallel; RRF and evidence policy stay separate. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 先取得已验证的活跃知识版本白名单，再在同一截止时间内并行召回BM25和kNN片段；融合排序与证据准入交给后续服务。
public class KnowledgeHybridSearchService {

    // 保存当前索引读写端口，由当前对象后续步骤读取。
    private final KnowledgeSearchStore store;
    // 保存快照或确认作用范围，由当前对象后续步骤读取。
    private final KnowledgeRetrievalScopePort scope;
    // 保存查询或文档向量，由当前对象后续步骤读取。
    private final EmbeddingClient embedding;
    // 保存搜索执行线程池，由当前对象后续步骤读取。
    private final ExecutorService executor;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final ProductSearchExecutionProperties properties;

    // 注入KnowledgeHybridSearchService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public KnowledgeHybridSearchService(KnowledgeSearchStore store, KnowledgeRetrievalScopePort scope,
            // 声明或传递embedding（查询或文档向量），保持调用参数与当前业务范围一致。
            EmbeddingClient embedding,
            // 明确选择当前用途的线程池，避免搜索执行与任务续租互相阻塞。
            @Qualifier("productSearchExecutor") ExecutorService executor,
            // 声明或传递properties（当前功能配置），保持调用参数与当前业务范围一致。
            ProductSearchExecutionProperties properties) {
        // 保存当前索引读写端口，供该对象后续业务步骤使用。
        this.store = store;
        // 保存快照或确认作用范围，供该对象后续业务步骤使用。
        this.scope = scope;
        // 保存查询或文档向量，供该对象后续业务步骤使用。
        this.embedding = embedding;
        // 保存搜索执行线程池，供该对象后续业务步骤使用。
        this.executor = executor;
        // 保存当前功能配置，供该对象后续业务步骤使用。
        this.properties = properties;
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 在SQL活跃版本白名单内并行召回知识BM25和kNN候选，返回两路结果供证据融合。
    public KnowledgeHybridSearchResult search(KnowledgeSearchIndexContract contract,
            // 声明或传递query（单路搜索或管理端筛选条件），保持调用参数与当前业务范围一致。
            KnowledgeHybridSearchQuery query) {
        // 未指定策略时使用知识召回默认TopK等配置，再进入完整检索流程。
        return search(contract,query,KnowledgeRetrievalSettings.defaults());
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 在SQL活跃版本白名单内并行召回知识BM25和kNN候选，返回两路结果供证据融合。
    public KnowledgeHybridSearchResult search(KnowledgeSearchIndexContract contract,
            // 声明或传递query（单路搜索或管理端筛选条件）、settings（当前知识召回策略），保持调用参数与当前业务范围一致。
            KnowledgeHybridSearchQuery query,KnowledgeRetrievalSettings settings) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (contract == null || query == null || settings == null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge search contract and query are required.");
        }
        // 记录操作开始的单调时间，用单调时钟计算统一截止时间和耗时。
        long started = System.nanoTime();
        // 保存已验证活跃知识版本白名单，由当前对象后续步骤读取。
        List<String> activeVersionIds;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 只接受SQL确认过的当前活跃知识版本，最多10000个，避免检索已撤销或未发布版本。
            activeVersionIds = List.copyOf(scope.findVerifiedActiveVersionIds(
                    // 传递知识来源标识、商品标识，用于当前结果组装或下一步核验。
                    query.sourceId(), query.productId(), 10_000));
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        } catch (RuntimeException exception) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new KnowledgeSearchUnavailableException();
        }
        // 活跃版本白名单为空时直接返回空候选和实际耗时，不向ES发无约束查询。
        if (activeVersionIds.isEmpty()) {
            // 返回保存知识BM25与kNN候选、各路命中数、耗时和模型降级原因对象。
            return new KnowledgeHybridSearchResult(List.of(), List.of(), 0, 0, 0, 0,
                    // 把单调时钟差值换算成毫秒，用于响应诊断和遥测。
                    elapsed(started), null);
        }
        // 初始化关键词异步任务为null，后续仅在对应步骤得到确认后更新。
        Future<TimedPage> keyword = null;
        // 初始化语义异步任务为null，后续仅在对应步骤得到确认后更新。
        Future<SemanticResult> semantic = null;
        // 将AtomicReference对象作为向量生成或ES检索阶段标记。
        var semanticStage = new AtomicReference<>(SemanticStage.EMBEDDING);
        // 将AtomicLong对象作为向量分路真正开始的时间。
        var semanticStartedAt = new AtomicLong();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 提交独立检索分路到有界线程池，让关键词与语义候选共享总截止时间。
            keyword = submit(() -> {
                // 记录当前分路开始的单调时间，用单调时钟计算统一截止时间和耗时。
                long routeStarted = System.nanoTime();
                // 返回TimedPage对象。
                return new TimedPage(store.search(contract,
                        // BM25分路使用白名单和配置的bm25TopK，单独记录实际分路耗时。
                        query.keyword(activeVersionIds, settings.bm25TopK())), elapsed(routeStarted));
            });
            // 提交独立检索分路到有界线程池，让关键词与语义候选共享总截止时间。
            semantic = submit(() -> semanticSearch(contract, query, activeVersionIds,
                    // 语义分路共享同一白名单和阶段标记，使用配置knnTopK。
                    semanticStage, semanticStartedAt,settings.knnTopK()));
            // 取得keywordResult：仅等待距统一截止时间剩余的时间，避免串行等待给每条分路重新分配完整超时。
            TimedPage keywordResult = await(keyword, deadline(started));
            // 取得keywordPage：比较可选页码，允许双方同时为空，其余情况必须是相同整数。
            KnowledgeSearchPage keywordPage = keywordResult.page();
            // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
            if (keywordPage.retriever() != KnowledgeSearchRetriever.BM25) {
                // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                throw new KnowledgeSearchUnavailableException();
            }
            // 保存semanticResult，由当前对象后续步骤读取。
            SemanticResult semanticResult;
            // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
            try {
                // 取得semanticResult：仅等待距统一截止时间剩余的时间，避免串行等待给每条分路重新分配完整超时。
                semanticResult = await(semantic, deadline(started));
            // 语义分路等待超时时先核对阶段；仅仍在模型向量生成阶段才允许关键词回退。
            } catch (TimeoutException exception) {
                // 只有仍处于向量生成阶段的超时才可降级；一旦已进入ES检索，超时按搜索故障处理。
                if (!semanticStage.compareAndSet(SemanticStage.EMBEDDING, SemanticStage.TIMED_OUT)) {
                    // 保留已经分类的异常供外层处理，避免将不同失败阶段错误地当作成功或降级。
                    throw exception;
                }
                // 结束或取消尚未完成的异步/心跳任务，避免请求结束后继续占用资源。
                semantic.cancel(true);
                // 若模型分路真正启动过则以其启动时间计时，否则从请求开始计时。
                long routeStarted = semanticStartedAt.get();
                // 将SemanticResult对象作为semanticResult。
                semanticResult = new SemanticResult(null, Degradation.EMBEDDING_UNAVAILABLE,
                        // 把单调时钟差值换算成毫秒，用于响应诊断和遥测。
                        elapsed(routeStarted == 0 ? started : routeStarted));
            }
            // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
            if (semanticResult.page() != null
                    && semanticResult.page().retriever()
                        // 语义结果必须标记KNN渠道，不能把其他渠道页冒充向量召回。
                        != KnowledgeSearchRetriever.KNN) {
                // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                throw new KnowledgeSearchUnavailableException();
            }
            // 返回保存知识BM25与kNN候选、各路命中数、耗时和模型降级原因对象。
            return new KnowledgeHybridSearchResult(keywordPage.items(),
                    // 比较可选页码，允许双方同时为空，其余情况必须是相同整数。
                    semanticResult.page() == null ? List.of() : semanticResult.page().items(),
                    // 传递检索总数、页码或单路结果页，用于当前结果组装或下一步核验。
                    keywordPage.total(), semanticResult.page() == null ? 0 : semanticResult.page().total(),
                    // 将纳秒耗时转成毫秒并限制在整数范围内。
                    keywordResult.millis(), semanticResult.millis(), elapsed(started),
                    // 传递模型召回降级原因，用于当前结果组装或下一步核验。
                    semanticResult.degradation());
        // 保留线程中断标记并终止等待，使取消操作能向上层传播。
        } catch (InterruptedException exception) {
            // 恢复当前线程中断标记，使上游取消请求不会在异常转换时被吞掉。
            Thread.currentThread().interrupt();
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new KnowledgeSearchUnavailableException();
        // 异步任务失败或超过统一截止时间时返回搜索不可用，不伪造成功空结果。
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            // 核验当日不可用次数之间的约束，条件不满足时按当前分支拒绝或处理。
            if (exception instanceof KnowledgeSearchUnavailableException unavailable) {
                // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                throw unavailable;
            }
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new KnowledgeSearchUnavailableException();
        // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
        } finally {
            // 关键词任务存在时取消或中断，确保请求结束后不再占用查询资源。
            if (keyword != null) {
                // 结束或取消尚未完成的异步/心跳任务，避免请求结束后继续占用资源。
                keyword.cancel(true);
            }
            // 语义任务也统一取消，超时回退不能留下后台模型调用继续运行。
            if (semantic != null) {
                // 结束或取消尚未完成的异步/心跳任务，避免请求结束后继续占用资源。
                semantic.cancel(true);
            }
        }
    }

    // 生成并校验查询向量后执行ES近邻检索；模型故障转成降级原因，ES故障仍属于搜索失败。
    private SemanticResult semanticSearch(KnowledgeSearchIndexContract contract,
            // 声明或传递query（单路搜索或管理端筛选条件）、activeVersionIds（已验证活跃知识版本白名单），保持调用参数与当前业务范围一致。
            KnowledgeHybridSearchQuery query, List<String> activeVersionIds,
            // 声明或传递stage（索引任务处理阶段）、startedAt（分路开始时间），保持调用参数与当前业务范围一致。
            AtomicReference<SemanticStage> stage, AtomicLong startedAt,int knnTopK) {
        // 记录操作开始的单调时间，用单调时钟计算统一截止时间和耗时。
        long started = System.nanoTime();
        // 记录语义任务真正开始的单调时间，让排队时间与分路执行时间可以区分。
        startedAt.set(started);
        // 保存模型返回的向量批次，由当前对象后续步骤读取。
        List<EmbeddingVector> vectors;
        // 保存已校验的向量召回查询，由当前对象后续步骤读取。
        KnowledgeSearchQuery vectorQuery;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 调用向量服务生成文本表示；随后核对批次数量、序号和索引维度。
            vectors = embedding.embed(List.of(query.text()));
            // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
            if (vectors == null || vectors.size() != 1 || vectors.getFirst() == null
                    || vectors.getFirst().index() != 0) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Invalid embedding result batch.");
            }
            // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
            if (vectors.getFirst().values().size() != contract.embeddingDimensions()) {
                // 返回SemanticResult对象。
                return new SemanticResult(null, Degradation.EMBEDDING_DIMENSION_MISMATCH, elapsed(started));
            }
            // 计算已校验的向量召回查询，使用已经校验过的当前批次或快照字段。
            vectorQuery = query.vector(vectors.getFirst().values(), activeVersionIds, knnTopK);
        // 模型额度耗尽时记录固定额度原因，按已有策略降级或停止付费处理。
        } catch (EmbeddingQuotaExhaustedException exception) {
            // 返回SemanticResult对象。
            return new SemanticResult(null, Degradation.EMBEDDING_QUOTA_EXHAUSTED, elapsed(started));
        // 模型返回维度与锁定契约不符，记录维度错误而不写入错误向量。
        } catch (EmbeddingDimensionMismatchException exception) {
            // 返回SemanticResult对象。
            return new SemanticResult(null, Degradation.EMBEDDING_DIMENSION_MISMATCH, elapsed(started));
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        } catch (RuntimeException exception) {
            // 返回SemanticResult对象。
            return new SemanticResult(null, Degradation.EMBEDDING_UNAVAILABLE, elapsed(started));
        }
        // 只有仍处于向量生成阶段的超时才可降级；一旦已进入ES检索，超时按搜索故障处理。
        if (Thread.currentThread().isInterrupted()
                // 只有成功从EMBEDDING切到VECTOR_SEARCH且未被中断时才发起ES查询；后续失败不作为模型降级。
                || !stage.compareAndSet(SemanticStage.EMBEDDING, SemanticStage.VECTOR_SEARCH)) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new KnowledgeSearchUnavailableException();
        }
        // 取得页码或单路结果页：根据当前用例执行有界检索，并校验结果符合该模块的候选和分页约定。
        KnowledgeSearchPage page = store.search(contract, vectorQuery);
        // 返回SemanticResult对象。
        return new SemanticResult(page, null, elapsed(started));
    }

    // 以请求开始时间加配置超时推导统一截止点。
    private long deadline(long started) {
        // 返回本步骤结果：以请求开始时间加配置超时推导统一截止点。
        return started + properties.timeout().toNanos();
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
                // 调用方日志追踪上下文缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
                if (callerContext == null) {
                    // 按保存的上下文设置或清空MDC；没有上下文时清空，避免线程池串用其他请求追踪信息。
                    MDC.clear();
                // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
                } else {
                    // 按保存的上下文设置或清空MDC；没有上下文时清空，避免线程池串用其他请求追踪信息。
                    MDC.setContextMap(callerContext);
                }
                // 返回本步骤结果：将当前日志追踪上下文复制到搜索线程，并在任务结束后恢复该线程原有上下文。
                return operation.call();
            // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
            } finally {
                // 执行线程原有日志追踪上下文缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
                if (previous == null) {
                    // 按保存的上下文设置或清空MDC；没有上下文时清空，避免线程池串用其他请求追踪信息。
                    MDC.clear();
                // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
                } else {
                    // 按保存的上下文设置或清空MDC；没有上下文时清空，避免线程池串用其他请求追踪信息。
                    MDC.setContextMap(previous);
                }
            }
        });
    }

    // 仅等待距统一截止时间剩余的时间，避免串行等待给每条分路重新分配完整超时。
    private <T> T await(Future<T> future, long deadline)
            // 等待方法显式保留异步失败、中断和超时三种语义。
            throws ExecutionException, InterruptedException, TimeoutException {
        // 记录截止前剩余等待时间，用单调时钟计算统一截止时间和耗时。
        long remaining = deadline - System.nanoTime();
        // 统一截止时间已到，立即抛超时而不是再分配一次完整等待时间。
        if (remaining <= 0) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new TimeoutException();
        }
        // 返回本步骤结果：仅等待距统一截止时间剩余的时间，避免串行等待给每条分路重新分配完整超时。
        return future.get(remaining, TimeUnit.NANOSECONDS);
    }

    // 把单调时钟差值换算成毫秒，用于响应诊断和遥测。
    private static long elapsed(long started) {
        // 返回单调时钟计算的耗时，避免系统时间调整影响持续时间。
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    // 保存可选向量召回页、模型降级原因和分路耗时。
    private record SemanticResult(KnowledgeSearchPage page, Degradation degradation, long millis) { }

    // 为单路召回页保留该分路实际耗时。
    private record TimedPage(KnowledgeSearchPage page, long millis) { }

    // 固定枚举含义：EMBEDDING：正在生成查询向量；VECTOR_SEARCH：已进入ES近邻查询；TIMED_OUT：截止时间已到。
    private enum SemanticStage { EMBEDDING, VECTOR_SEARCH, TIMED_OUT }
}
