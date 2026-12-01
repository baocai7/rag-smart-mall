// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入*，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.*;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.infrastructure.*;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入*，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.*;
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

/** Ordinary BM25 fallback: no model, no relaxed constraints and no whole-catalog SQL search. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 导购的普通关键词检索入口：以BM25获取前100个商品，在MySQL复核原有硬条件后最多展示10张商品卡片。
public class GuideOrdinarySearchService {
    // 保存当前索引读写端口，由当前对象后续步骤读取。
    private final ProductSearchStore store;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 保存当前目录商品卡片查询服务，由当前对象后续步骤读取。
    private final PublicProductCardQueryService cards;
    // 保存商品目录事实查询服务，由当前对象后续步骤读取。
    private final GuideCatalogConfirmationService catalog;
    // 保存搜索执行线程池，由当前对象后续步骤读取。
    private final ExecutorService executor;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final ProductSearchExecutionProperties properties;
    // 注入GuideOrdinarySearchService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public GuideOrdinarySearchService(ProductSearchStore store,ProductSearchIndexProvisioner indexes,
            // 声明或传递cards（当前目录商品卡片查询服务）、catalog（商品目录事实查询服务），保持调用参数与当前业务范围一致。
            PublicProductCardQueryService cards,GuideCatalogConfirmationService catalog,
            // 明确选择当前用途的线程池，避免搜索执行与任务续租互相阻塞。
            @Qualifier("productSearchExecutor") ExecutorService executor,ProductSearchExecutionProperties properties){
        // 保存当前索引读写端口、索引契约与代际管理服务、当前目录商品卡片查询服务、商品目录事实查询服务、搜索执行线程池、当前功能配置，供该对象后续业务步骤使用。
        this.store=store;
        // 保存索引契约与代际管理服务、当前目录商品卡片查询服务、商品目录事实查询服务、搜索执行线程池、当前功能配置，供该对象后续业务步骤使用。
        this.indexes=indexes;
        // 保存当前目录商品卡片查询服务、商品目录事实查询服务、搜索执行线程池、当前功能配置，供该对象后续业务步骤使用。
        this.cards=cards;
        // 保存商品目录事实查询服务、搜索执行线程池、当前功能配置，供该对象后续业务步骤使用。
        this.catalog=catalog;
        // 保存搜索执行线程池、当前功能配置，供该对象后续业务步骤使用。
        this.executor=executor;
        // 保存当前功能配置，供该对象后续业务步骤使用。
        this.properties=properties;
    }
    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation=Propagation.NEVER)
    // 用BM25获取前100个候选，按当前目录逐项复核全部硬条件，最终最多展示10个商品。
    public Result search(GuideCandidateRequest input){
        // 保存应用层搜索条件，由当前对象后续步骤读取。
        final GuideCandidateCriteria criteria;
        // 传递查询文本、类目标识、预算下界、预算上界、使用场景、SKU规格条件、排除品牌列表、仅有库存条件，用于当前结果组装或下一步核验。
        try{criteria=new GuideCandidateCriteria(input.text(),input.categoryId(),input.budgetMin(),input.budgetMax(),input.scenario(),input.specs(),input.excludeBrands(),input.onlyInStock());}
        // 保留已明确分类的业务错误，避免统一包装时丢失权限或状态冲突语义。
        catch(RuntimeException ex){throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid guide search conditions.");}
        // 记录操作开始的单调时间，用单调时钟计算统一截止时间和耗时。
        long started=System.nanoTime();
        // 初始化待等待或取消的异步任务为null，后续仅在对应步骤得到确认后更新。
        Future<ProductSearchPage> task=null;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
            if(catalog.fingerprint(criteria.categoryId(),criteria.specs(),criteria.excludeBrands()).isEmpty())
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide catalog changed; review the current preferences.");
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var contract=indexes.configuredContract();
            // 在创建或访问正式商品索引前要求向量维度已经锁定。
            contract.requireProvisionable();
            // Index aggregate price/stock cannot establish same-SKU eligibility. Revalidate all those facts in MySQL.
            // 将单路商品召回条件对象作为单路搜索或管理端筛选条件。
            var query=new ProductSearchQuery(criteria.text(),criteria.categoryId(),null,null,null,false,1,100,List.of());
            // 复制调用方日志追踪上下文，跨线程执行后可以准确恢复。
            var context=MDC.getCopyOfContextMap();
            // 提交独立检索分路到有界线程池，让关键词与语义候选共享总截止时间。
            task=executor.submit(()->{
                // 复制当前线程原有日志追踪上下文，跨线程执行后可以准确恢复。
                var previous=MDC.getCopyOfContextMap();
                // 按保存的上下文设置或清空MDC；没有上下文时清空，避免线程池串用其他请求追踪信息。
                try{if(context==null)MDC.clear();else MDC.setContextMap(context);return store.search(contract,query);}
                // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
                finally{if(previous==null)MDC.clear();else MDC.setContextMap(previous);}
            });
            // 计算并保存页码或单路结果页，供当前步骤的后续校验或结果组装使用。
            var page=task.get(properties.timeout().toNanos(),TimeUnit.NANOSECONDS);
            // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
            if(page==null || page.page()!=1 || page.pageSize()!=100 || !page.totalIsExact() || page.items().size()>100
                    || page.total()<page.items().size() || page.items().stream().anyMatch(Objects::isNull)
                    || page.items().stream().map(ProductSearchHit::productId).distinct().count()!=page.items().size())throw new ProductSearchUnavailableException();
            // 取得检索命中列表：按商品游标读取有界重建清单，可只读取尚未确认的条目。
            var hits=page.items();
            // 计算从MySQL核验通过的商品卡片表：从当前候选提取商品标识、类目标识、预算下界、预算上界并转换为下一步需要的模型。
            var eligible=cards.findGuideEligible(hits.stream().map(h->Long.parseLong(h.productId())).toList(),criteria.categoryId(),criteria.budgetMin(),criteria.budgetMax(),
                    // 按商品或文档标识建立映射，后续按原召回顺序补齐当前业务投影。
                    criteria.specs(),criteria.excludeBrands(),criteria.onlyInStock()).stream().collect(Collectors.toMap(c->c.product().id(),Function.identity()));
            // 计算ordered：从当前候选提取商品标识并转换为下一步需要的模型。
            var ordered=hits.stream().map(h->eligible.get(h.productId())).filter(Objects::nonNull).toList();
            // 返回Result对象。
            return new Result(ordered.subList(0,Math.min(10,ordered.size())),ordered.size(),ordered.size()!=hits.size(),
                    // 传递每页条数、是否还有下一页，用于当前结果组装或下一步核验。
                    hits.size()==100 || page.hasNext(),millis(started));
        // 保留已明确分类的业务错误，避免统一包装时丢失权限或状态冲突语义。
        }catch(ApiException ex){if(ex.errorCode()==ErrorCode.STATE_CONFLICT)throw ex;
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw unavailable();}
        // 保留线程中断标记并终止等待，使取消操作能向上层传播。
        catch(InterruptedException ex){Thread.currentThread().interrupt();
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new CancellationException("Guide ordinary search cancelled.");}
        // 异步任务失败或超过统一截止时间时返回搜索不可用，不伪造成功空结果。
        catch(ExecutionException | TimeoutException | RuntimeException ex){throw unavailable();}
        // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
        finally{if(task!=null)task.cancel(true);}
    }
    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private static ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Guide ordinary search is temporarily unavailable.");}
    // 将纳秒耗时转成毫秒并限制在整数范围内。
    private static int millis(long started){return (int)Math.min(Integer.MAX_VALUE,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started));}
    // 此用例返回的数据及状态标记，集合采用不可变副本。
    public record Result(List<GuideProductCard> products,int candidateCount,boolean filtered,boolean windowFull,int durationMs){
        // 创建不可变值对象时规范化输入并校验本模型的不变量，集合使用防御性副本。
        public Result{products=List.copyOf(products);}
    }
}
