// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入CatalogProductIndexQueryService，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
// 引入EmbeddingContractDescriptor，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入ProductSearchIndexProperties，用于绑定商品搜索索引代际、维度和分词器，结合部署资源前缀构造索引契约。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
// 引入ProductSearchIndexProvisioner，用于创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入*，表达UTC业务时间、日期范围或持续时间。
import java.time.*;
// 引入*，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.*;
// 引入*，记录固定业务事件或跨线程传递追踪上下文。
import org.slf4j.*;
// 引入Qualifier，选择明确的依赖注入构造器或用途线程池。
import org.springframework.beans.factory.annotation.Qualifier;
// 引入ConditionalOnProperty，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入*，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.*;

// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 只在对应功能开关明确开启时注册此后台组件。
@ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
// 分页扫描商品目录，预留模型调用预算，写入新代际并记录检查点；定点修复只重算目标商品，其余商品复用已核验向量。
public class ProductRebuildExecutor {
    // 记录固定业务事件、计数与耗时，不写原始搜索文本、向量或底层异常内容。
    private static final Logger LOG=LoggerFactory.getLogger(ProductRebuildExecutor.class);
    // 保存带隔离令牌的任务租约服务，由当前对象后续步骤读取。
    private final ProductRebuildLeaseService leases;
    // 保存商品目录事实查询服务，由当前对象后续步骤读取。
    private final CatalogProductIndexQueryService catalog;
    // 保存商品投影写入服务，由当前对象后续步骤读取。
    private final ProductIndexingService indexing;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 保存商品索引配置，由当前对象后续步骤读取。
    private final ProductSearchIndexProperties indexProperties;
    // 保存模型契约描述服务，由当前对象后续步骤读取。
    private final EmbeddingContractDescriptor embeddings;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final ProductRebuildProperties properties;
    // 保存独立续租调度器，由当前对象后续步骤读取。
    private final ScheduledExecutorService heartbeat;
    // 保存可注入时钟，由当前对象后续步骤读取。
    private final Clock clock;
    // 注入ProductRebuildExecutor所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductRebuildExecutor(ProductRebuildLeaseService leases,CatalogProductIndexQueryService catalog,ProductIndexingService indexing,
            // 声明或传递indexes（索引契约与代际管理服务）、indexProperties（商品索引配置）、embeddings（模型契约描述服务），保持调用参数与当前业务范围一致。
            ProductSearchIndexProvisioner indexes,ProductSearchIndexProperties indexProperties,EmbeddingContractDescriptor embeddings,
            // 声明或传递properties（当前功能配置）、heartbeat（独立续租调度器）、clock（可注入时钟），保持调用参数与当前业务范围一致。
            ProductRebuildProperties properties,@Qualifier("productRebuildHeartbeatScheduler")ScheduledExecutorService heartbeat,Clock clock){
        // 保存带隔离令牌的任务租约服务、商品目录事实查询服务、商品投影写入服务、索引契约与代际管理服务、商品索引配置、模型契约描述服务、当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.leases=leases;
        // 保存商品目录事实查询服务、商品投影写入服务、索引契约与代际管理服务、商品索引配置、模型契约描述服务、当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.catalog=catalog;
        // 保存商品投影写入服务、索引契约与代际管理服务、商品索引配置、模型契约描述服务、当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.indexing=indexing;
        // 保存索引契约与代际管理服务、商品索引配置、模型契约描述服务、当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.indexes=indexes;
        // 保存商品索引配置、模型契约描述服务、当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.indexProperties=indexProperties;
        // 保存模型契约描述服务、当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.embeddings=embeddings;
        // 保存当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.properties=properties;
        // 保存独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.heartbeat=heartbeat;
        // 保存可注入时钟，供该对象后续业务步骤使用。
        this.clock=clock;
    }
    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation=Propagation.NEVER)
    // 在事务外执行已领取任务，定时续租并监控最长运行时间，结束时停止心跳。
    public void execute(ProductRebuildClaim claim){
        // 要求任务命名空间属于本部署，不能由当前worker处理其他环境的重建。
        if(!indexes.configuredContract().indexPrefix().equals(claim.job().namespace()))throw new IllegalArgumentException("Rebuild namespace does not belong to this worker.");
        // 为本次批处理建立独立租约监控，按配置间隔启动心跳。
        var monitor=new Monitor(claim,Thread.currentThread());
        // 启动独立周期心跳，避免业务网络调用阻塞时租约无人维护。
        var task=heartbeat.scheduleWithFixedDelay(monitor::tick,properties.heartbeatIntervalMs(),properties.heartbeatIntervalMs(),TimeUnit.MILLISECONDS);
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 先确认租约，再读取当前模型契约和此次领取时固定的重建任务。
            monitor.check();
            // 计算并保存当前模型契约，供当前步骤的后续校验或结果组装使用。
            var model=embeddings.describe(indexProperties.analyzer());
            // 将当前已读取的重建任务快照作为当前已读取的重建任务快照。
            var job=claim.job();
            // 模型指纹或维度发生变化即记CONTRACT_CHANGED并停止，禁止同一代际混入不同模型向量。
            if(!model.fingerprint().equals(job.contractFingerprint())||!java.util.Objects.equals(model.dimensions(),job.embeddingDimensions())){leases.fail(claim,ProductRebuildFailure.CONTRACT_CHANGED);
                // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
                return;}
            // 模型当前未配置时记录依赖不可用，不发起本批付费调用。
            if(!model.configured()){leases.fail(claim,ProductRebuildFailure.INDEX_OR_MODEL_UNAVAILABLE);
                // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
                return;}
            // 区分定点修复与全量重建；修复任务额外核验已发布向量来源或商品作用域。
            if(job.isRepair()){
                // 修复必须引用当前契约下已发布且已验证的源任务，否则拒绝复用向量。
                if(!leases.repairSourceVerified(job)){leases.fail(claim,ProductRebuildFailure.REPAIR_SOURCE_CONTRACT_UNVERIFIED);
                    // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
                    return;}
                // 只验证源代际存在和mapping；失败时记录修复源不可用，不在此处补建源索引。
                try{indexes.verifyVersion(job.sourceGeneration());}catch(RuntimeException e){leases.fail(claim,ProductRebuildFailure.REPAIR_SOURCE_UNAVAILABLE);
                    // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
                    return;}
            }
            // 准备目标代际后再次检查租约，远程操作期间不持有SQL事务。
            indexes.provisionVersion(job.targetGeneration());
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            monitor.check();
            // 按上次扫描游标多取1个ID，用来判断本批之后是否还有商品。
            var ids=catalog.scanProductIds(job.scanAfterId(),properties.batchSize()+1);
            // 将已处理的商品扫描游标作为上一页末尾的标识游标。
            long cursor=job.scanAfterId();
            // 遍历本批任务或文档，逐项处理并保持当前批次的业务约束。
            for(long id:ids.stream().limit(properties.batchSize()).toList()){
                // 每个商品开始前检查租约，并读取最新目录投影快照。
                monitor.check();
                // 计算并保存已验证目录或知识快照，供当前步骤的后续校验或结果组装使用。
                var snapshot=catalog.snapshot(id);
                // 扫描ID对应商品已经消失时记录CATALOG_ROW_DISAPPEARED，不能默默漏过而认定重建完整。
                if(snapshot.isEmpty()){leases.fail(claim,ProductRebuildFailure.CATALOG_ROW_DISAPPEARED);
                    // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
                    return;}
                // 全量重建始终重算；定点修复仅对指定商品重算，其他商品复制已验证向量。
                boolean regenerate=!job.isRepair()||id==job.repairProductId();
                // 只有需要重新生成且当前可索引的商品才预留最多模型调用次数，下架墓碑或向量复用无需付费预算。
                int reservation=regenerate&&snapshot.get().product().isPresent()?model.maximumAttempts():0;
                // 在模型调用之前提交预算预留；权限、数量或调用上限检查不通过则立即停止。
                if(!leases.reserve(claim,id,reservation))return;
                // 在租约检查包围下重算写入或复用写入，避免失去所有权后继续确认。
                monitor.check();
                // 取得当前业务处理结果：面向后台重建的指定目标代际写入当前商品投影。
                var result=regenerate?indexing.writeInto(snapshot.get(),job.targetGeneration()):indexing.reuseInto(snapshot.get(),job.sourceGeneration(),job.targetGeneration());
                // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
                monitor.check();
                // 只有当前令牌仍有效时保存版本检查点，然后才把扫描游标推进到此商品。
                if(!leases.checkpoint(claim,id,result.version()))return;
                // 将扫描游标推进到刚刚完成并保存检查点的商品ID。
                cursor=id;
            }
            // 两次扫描均表明无后续商品才标READY；修复还必须确认目标商品确实进入清单，否则以目标消失失败结束。
            boolean ready=ids.size()<=properties.batchSize()&&catalog.scanProductIds(cursor,1).isEmpty();
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            monitor.check();
            // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
            if(ready&&job.isRepair()&&!leases.repairTargetSeen(job)){leases.fail(claim,ProductRebuildFailure.REPAIR_TARGET_DISAPPEARED);
                // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
                return;}leases.release(claim,ready);
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        }catch(RuntimeException e){
            // 停止监控，并仅清除由当前监控器发出的线程中断标记。
            monitor.close();
            // 只有未失租且线程未被外部取消时才写本次失败，过期worker不再修改任务状态。
            if(!monitor.lost&&!Thread.currentThread().isInterrupted()){
                // 监控已超时则记批次超时，否则按执行异常选择固定重建错误码。
                ProductRebuildFailure code=monitor.timedOut?ProductRebuildFailure.BUILD_BATCH_TIMEOUT:failure(e);
                // 受租约保护地记录失败，仅输出任务ID、固定码和是否确认写回。
                boolean recorded=leases.fail(claim,code);
                // 只记录固定事件、业务标识和状态/耗时，避免把原始查询、向量或底层异常正文写入日志。
                LOG.warn("product_rebuild_failed jobId={} code={} recorded={}",claim.job().id(),code,recorded);
            }
        // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
        }finally{monitor.close();
            // 结束或取消尚未完成的异步/心跳任务，避免请求结束后继续占用资源。
            task.cancel(false);}
    }
    // 把内部失败原因转换为可跨模块传播的固定异常或错误枚举。
    private ProductRebuildFailure failure(RuntimeException e){
        // 向量复用异常直接保留其精确原因，区分源不可用与源版本不符。
        if(e instanceof ProductIndexReuseException reuse)return reuse.failure();
        // 模型/写入执行错误按固定映射转成重建失败码，不传播底层异常正文。
        if(e instanceof ProductIndexExecutionException index)return switch(index.failure()){
            // 将模型每日调用限额映射成固定重建失败码。
            case MODEL_DAILY_CALL_LIMIT->ProductRebuildFailure.MODEL_DAILY_CALL_LIMIT;
            // 保留模型额度耗尽的固定失败语义。
            case MODEL_QUOTA_EXHAUSTED->ProductRebuildFailure.MODEL_QUOTA_EXHAUSTED;
            // 保留模型与索引维度不一致的固定失败语义。
            case EMBEDDING_DIMENSION_MISMATCH->ProductRebuildFailure.EMBEDDING_DIMENSION_MISMATCH;
            // 未匹配的输入或失败原因走默认拒绝/不可用分支，不放宽当前契约。
            default->ProductRebuildFailure.INDEX_OR_MODEL_UNAVAILABLE;
        };
        // 返回本步骤结果：把内部失败原因转换为可跨模块传播的固定异常或错误枚举。
        return ProductRebuildFailure.INDEX_OR_MODEL_UNAVAILABLE;
    }
    // 监控当前租约与最长运行时间，在心跳失败时中断执行线程。
    private final class Monitor {
        // 监控器保存领取凭据、执行线程、不可延长的截止时间，以及关闭/中断/失租/超时标记。
        final ProductRebuildClaim claim;
        // 按当前时钟与配置最长运行时间固定截止点，续租不延长本次操作的总时限。
        final Thread thread;
        // 按当前时钟与配置最长运行时间固定截止点，续租不延长本次操作的总时限。
        final Instant deadline=clock.instant().plus(properties.maxBatchRunTime());
        // 声明或传递closed（监控器是否已关闭）、lost（是否已失去租约），保持调用参数与当前业务范围一致。
        boolean closed,ownInterrupt;
        // 声明或传递lost（是否已失去租约），保持调用参数与当前业务范围一致。
        volatile boolean lost,timedOut;
        // 绑定本次领取和业务线程，监控器只干预这个任务。
        Monitor(ProductRebuildClaim claim,Thread thread){this.claim=claim;
            // 保存被监控的工作线程，供该对象后续业务步骤使用。
            this.thread=thread;}
        // 周期续租；续租失败时中断业务线程，尽快阻止失去租约的任务继续远程操作。
        synchronized void tick(){if(closed)return;
            // 在心跳错误边界内续租，失败时由监控器标记失租并通知业务线程停止。
            try{renew();}catch(RuntimeException e){ownInterrupt=true;thread.interrupt();}}
        // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
        synchronized void check(){if(lost||timedOut||thread.isInterrupted())throw new IllegalStateException("Rebuild lease stopped.");
            // 核验最长运行时间并向SQL续租；失败后标记已失去租约。
            renew();}
        // 核验最长运行时间并向SQL续租；失败后标记已失去租约。
        void renew(){if(!clock.instant().isBefore(deadline)){timedOut=true;
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Rebuild batch time bound reached.");}try{if(!leases.heartbeat(claim)){lost=true;
                    // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                    throw new IllegalStateException("Rebuild lease lost.");}}catch(RuntimeException e){lost=true;
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Rebuild heartbeat could not be confirmed.");}}
        // 停止监控，并仅清除由当前监控器发出的线程中断标记。
        synchronized void close(){closed=true;
            // 核验是否由当前监控器发出中断之间的约束，条件不满足时按当前分支拒绝或处理。
            if(ownInterrupt){Thread.interrupted();
                // 计算并保存是否由当前监控器发出中断，供当前步骤的后续校验或结果组装使用。
                ownInterrupt=false;}}
    }
}
