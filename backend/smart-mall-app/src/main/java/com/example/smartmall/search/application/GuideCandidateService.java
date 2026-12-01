// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入GuideProductCard，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.GuideProductCard;
// 引入PublicProductCardQueryService，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.PublicProductCardQueryService;
// 引入EmbeddingClient，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingClient;
// 引入GuideCandidateCriteria，用于仅接受显式导购条件。
import com.example.smartmall.search.domain.GuideCandidateCriteria;
// 引入GuideVectorCandidateStore，用于导购向量候选读取端口。
import com.example.smartmall.search.domain.GuideVectorCandidateStore;
// 引入ProductSearchHit，用于商品索引命中投影。
import com.example.smartmall.search.domain.ProductSearchHit;
// 引入ProductSearchUnavailableException，用于商品搜索不可用的固定异常，公开接口据此返回503而非假装零结果。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入ProductSearchExecutionProperties，用于绑定搜索总超时、工作线程数和队列容量，并提供默认值及合理边界。
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
// 引入ProductSearchIndexProvisioner，用于创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入可追加列表，逐项组装候选、批次或条件。
import java.util.ArrayList;
// 引入哈希集合，用于检查标识去重。
import java.util.HashSet;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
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
// 引入函数式映射契约，传递投影构造逻辑。
import java.util.function.Function;
// 引入流收集器，将命中转换为按标识索引的映射。
import java.util.stream.Collectors;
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

/** Day53 application boundary; no model extraction, conversation mutation or generated recommendation. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 生成导购查询向量，从已发布索引召回最多100个商品，再用MySQL核对同一SKU的预算、规格与库存资格；候选数只描述这个窗口。
public class GuideCandidateService {
    // 保存查询或文档向量，由当前对象后续步骤读取。
    private final EmbeddingClient embedding;
    // 保存当前索引读写端口，由当前对象后续步骤读取。
    private final GuideVectorCandidateStore store;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 保存当前目录商品卡片查询服务，由当前对象后续步骤读取。
    private final PublicProductCardQueryService cards;
    // 保存搜索执行线程池，由当前对象后续步骤读取。
    private final ExecutorService executor;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final ProductSearchExecutionProperties properties;

    // 注入GuideCandidateService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public GuideCandidateService(EmbeddingClient embedding, GuideVectorCandidateStore store,
            // 声明或传递indexes（索引契约与代际管理服务）、cards（当前目录商品卡片查询服务），保持调用参数与当前业务范围一致。
            ProductSearchIndexProvisioner indexes, PublicProductCardQueryService cards,
            // 明确选择当前用途的线程池，避免搜索执行与任务续租互相阻塞。
            @Qualifier("productSearchExecutor") ExecutorService executor, ProductSearchExecutionProperties properties) {
        // 保存查询或文档向量、当前索引读写端口、索引契约与代际管理服务、当前目录商品卡片查询服务，供该对象后续业务步骤使用。
        this.embedding=embedding;
        // 保存当前索引读写端口、索引契约与代际管理服务、当前目录商品卡片查询服务，供该对象后续业务步骤使用。
        this.store=store;
        // 保存索引契约与代际管理服务、当前目录商品卡片查询服务，供该对象后续业务步骤使用。
        this.indexes=indexes;
        // 保存当前目录商品卡片查询服务，供该对象后续业务步骤使用。
        this.cards=cards;
        // 保存搜索执行线程池、当前功能配置，供该对象后续业务步骤使用。
        this.executor=executor;
        // 保存当前功能配置，供该对象后续业务步骤使用。
        this.properties=properties;
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 从显式导购条件召回前100个向量候选，再按同SKU预算、规格、品牌和库存用MySQL复核。
    public Result find(GuideCandidateRequest input) {
        // 保存应用层搜索条件，由当前对象后续步骤读取。
        final GuideCandidateCriteria criteria;
        // 传递查询文本、类目标识、预算下界、预算上界，用于当前结果组装或下一步核验。
        try { criteria=new GuideCandidateCriteria(input.text(),input.categoryId(),input.budgetMin(),input.budgetMax(),
                // 传递使用场景、SKU规格条件、排除品牌列表、仅有库存条件，用于当前结果组装或下一步核验。
                input.scenario(),input.specs(),input.excludeBrands(),input.onlyInStock()); }
        // 保留已明确分类的业务错误，避免统一包装时丢失权限或状态冲突语义。
        catch (IllegalArgumentException ex) { throw new com.example.smartmall.shared.error.ApiException(
                com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED,"Invalid guide candidate conditions."); }
        // 完成导购领域条件构造后进入真正召回路径，统一将运行依赖故障映射为不可用。
        try { return find(criteria); }
        // 保留已明确分类的业务错误，避免统一包装时丢失权限或状态冲突语义。
        catch (RuntimeException ex) { throw new com.example.smartmall.shared.error.ApiException(
                com.example.smartmall.shared.error.ErrorCode.DEPENDENCY_UNAVAILABLE,"Guide candidates are temporarily unavailable."); }
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 从显式导购条件召回前100个向量候选，再按同SKU预算、规格、品牌和库存用MySQL复核。
    public Result find(GuideCandidateCriteria criteria) {
        // 初始化待等待或取消的异步任务为null，后续仅在对应步骤得到确认后更新。
        Future<List<ProductSearchHit>> task = null;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var contract = indexes.configuredContract();
            // 在创建或访问正式商品索引前要求向量维度已经锁定。
            contract.requireProvisionable();
            // 复制调用方日志追踪上下文，跨线程执行后可以准确恢复。
            var context = MDC.getCopyOfContextMap();
            // 提交独立检索分路到有界线程池，让关键词与语义候选共享总截止时间。
            task = executor.submit(() -> {
                // 复制当前线程原有日志追踪上下文，跨线程执行后可以准确恢复。
                var previous = MDC.getCopyOfContextMap();
                // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
                try {
                    // 向工作线程设置调用方追踪上下文；无上下文时清空，结束时按原值恢复。
                    if (context == null) MDC.clear(); else MDC.setContextMap(context);
                    // 调用向量服务生成文本表示；随后核对批次数量、序号和索引维度。
                    var batch = embedding.embed(List.of(criteria.embeddingText()));
                    // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
                    if (batch == null || batch.size()!=1 || batch.getFirst()==null || batch.getFirst().index()!=0
                            || batch.getFirst().values().size()!=contract.embeddingDimensions()) {
                        // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                        throw new ProductSearchUnavailableException();
                    }
                    // 返回本步骤结果：根据明确导购条件召回向量候选，并用当前目录事实复核资格。
                    return store.search(contract, criteria, batch.getFirst().values());
                // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
                } finally {
                    // 向工作线程设置调用方追踪上下文；无上下文时清空，结束时按原值恢复。
                    if (previous == null) MDC.clear(); else MDC.setContextMap(previous);
                }
            });
            // 计算并保存检索命中列表，供当前步骤的后续校验或结果组装使用。
            var hits = task.get(properties.timeout().toNanos(), TimeUnit.NANOSECONDS);
            // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
            if (hits == null || hits.size()>100 || hits.stream().anyMatch(h -> h==null)
                    || new HashSet<>(hits.stream().map(ProductSearchHit::productId).toList()).size()!=hits.size()) {
                // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                throw new ProductSearchUnavailableException();
            }
            // 计算从MySQL核验通过的商品卡片表：从当前候选提取商品标识并转换为下一步需要的模型。
            var eligible = cards.findGuideEligible(hits.stream().map(h -> Long.parseLong(h.productId())).toList(),
                    // 传递类目标识、预算下界、预算上界、SKU规格条件，用于当前结果组装或下一步核验。
                    criteria.categoryId(), criteria.budgetMin(), criteria.budgetMax(), criteria.specs(),
                    // 按当前业务规则转换并收集候选，保持排名和窗口边界。
                    criteria.excludeBrands(), criteria.onlyInStock()).stream()
                    // 按商品或文档标识建立映射，后续按原召回顺序补齐当前业务投影。
                    .collect(Collectors.toMap(card -> card.product().id(), Function.identity()));
            // 创建可追加的经过资格复核的候选，按本步骤处理顺序收集数据。
            List<GuideProductCard> candidates = new ArrayList<>();
            // 遍历当前召回命中，逐项处理并保持当前批次的业务约束。
            for (var hit : hits) {
                // 根据当前标识或批次位置取得当前目录商品卡片，供资格或一致性核验。
                var card = eligible.get(hit.productId());
                // 已提供当前目录商品卡片时才执行该可选分支，不把缺省值当作有效条件。
                if (card != null) candidates.add(card);
            }
            // 返回Result对象。
            return new Result(List.copyOf(candidates), candidates.size(), candidates.size()!=hits.size(),
                    // 传递每页条数，用于当前结果组装或下一步核验。
                    hits.size()==100, candidates.isEmpty() ? "NO_CANDIDATES_IN_WINDOW"
                            : candidates.size()>20 ? "NEEDS_NARROWING" : "CANDIDATES");
        // 保留线程中断标记并终止等待，使取消操作能向上层传播。
        } catch (InterruptedException ex) {
            // 恢复当前线程中断标记，使上游取消请求不会在异常转换时被吞掉。
            Thread.currentThread().interrupt();
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ProductSearchUnavailableException();
        // 异步任务失败或超过统一截止时间时返回搜索不可用，不伪造成功空结果。
        } catch (ExecutionException | TimeoutException | RuntimeException ex) {
            // Missing/failed dependencies are never a successful empty candidate set or a SQL search fallback.
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ProductSearchUnavailableException();
        // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
        } finally {
            // 只对已成功提交的异步任务执行取消，避免结束后仍占用检索资源。
            if (task != null) task.cancel(true);
        }
    }

    /** candidateCount is the revalidated top-100 window size, never an exact whole-catalog count. */
    // 此用例返回的数据及状态标记，集合采用不可变副本。
    public record Result(List<GuideProductCard> candidates, int candidateCount, boolean indexStale,
            // 声明或传递windowFull（候选窗口是否已满）、outcome（本次操作结果），保持调用参数与当前业务范围一致。
            boolean windowFull, String outcome) { }
}
