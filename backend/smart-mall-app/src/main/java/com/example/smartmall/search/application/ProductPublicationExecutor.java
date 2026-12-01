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
// 引入非空检查和可空值一致性比较工具。
import java.util.Objects;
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
// 核验新代际覆盖重建清单与当前商品状态，在租约和权限允许时切换读别名，再推进SQL路由和投影确认。
public class ProductPublicationExecutor {
    // 记录固定业务事件、计数与耗时，不写原始搜索文本、向量或底层异常内容。
    private static final Logger LOG=LoggerFactory.getLogger(ProductPublicationExecutor.class);
    // 保存带隔离令牌的任务租约服务，由当前对象后续步骤读取。
    private final ProductPublicationLeaseService leases;
    // 保存ES代际发布端口，由当前对象后续步骤读取。
    private final ProductIndexPublication publication;
    // 保存商品目录事实查询服务，由当前对象后续步骤读取。
    private final CatalogProductIndexQueryService catalog;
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
    // 注入ProductPublicationExecutor所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductPublicationExecutor(ProductPublicationLeaseService leases,ProductIndexPublication publication,
            // 声明或传递catalog（商品目录事实查询服务）、indexes（索引契约与代际管理服务）、indexProperties（商品索引配置），保持调用参数与当前业务范围一致。
            CatalogProductIndexQueryService catalog,ProductSearchIndexProvisioner indexes,ProductSearchIndexProperties indexProperties,
            // 声明或传递embeddings（模型契约描述服务）、properties（当前功能配置），保持调用参数与当前业务范围一致。
            EmbeddingContractDescriptor embeddings,ProductRebuildProperties properties,
            // 明确选择当前用途的线程池，避免搜索执行与任务续租互相阻塞。
            @Qualifier("productRebuildHeartbeatScheduler")ScheduledExecutorService heartbeat,Clock clock){
        // 保存带隔离令牌的任务租约服务、ES代际发布端口、商品目录事实查询服务、索引契约与代际管理服务、商品索引配置，供该对象后续业务步骤使用。
        this.leases=leases;
        // 保存ES代际发布端口、商品目录事实查询服务、索引契约与代际管理服务、商品索引配置，供该对象后续业务步骤使用。
        this.publication=publication;
        // 保存商品目录事实查询服务、索引契约与代际管理服务、商品索引配置，供该对象后续业务步骤使用。
        this.catalog=catalog;
        // 保存索引契约与代际管理服务、商品索引配置，供该对象后续业务步骤使用。
        this.indexes=indexes;
        // 保存商品索引配置，供该对象后续业务步骤使用。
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
    public void execute(ProductPublicationClaim claim){
        // 核验索引契约与代际管理服务、部署索引命名空间、当前任务的租约凭据、当前已读取的重建任务快照之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!indexes.configuredContract().indexPrefix().equals(claim.job().namespace()))throw new IllegalArgumentException("Publication namespace does not belong to this worker.");
        // 将Monitor对象作为当前任务的心跳和截止时间监控器。
        var monitor=new Monitor(claim,Thread.currentThread());
        // 启动独立周期心跳，避免业务网络调用阻塞时租约无人维护。
        var task=heartbeat.scheduleWithFixedDelay(monitor::tick,properties.heartbeatIntervalMs(),properties.heartbeatIntervalMs(),TimeUnit.MILLISECONDS);
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 先续租再观察真实ES读别名，决定本轮是发起切换还是恢复已切换后的SQL对账。
            monitor.check();
            // 计算并保存当前已读取的重建任务快照，供当前步骤的后续校验或结果组装使用。
            var job=claim.job();
            // 取得alias：只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
            var alias=publication.inspect(job);
            // 别名既不在预期源代也不在目标代时为冲突，不能覆盖第三方代际。
            if(alias==ProductIndexPublication.AliasState.CONFLICT)throw rejected(ProductPublicationFailure.PUBLISH_ALIAS_CONFLICT);
            // 别名仍在源代时才允许执行新的覆盖核验、权限核验和切换操作。
            if(alias==ProductIndexPublication.AliasState.SOURCE){
                // 计算并保存索引契约，供当前步骤的后续校验或结果组装使用。
                var contract=embeddings.describe(indexProperties.analyzer());
                // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
                if(!Objects.equals(contract.dimensions(),job.embeddingDimensions())||!Objects.equals(contract.fingerprint(),job.contractFingerprint()))
                    // 将当前不满足的执行前提映射为固定失败码，禁止确认成功。
                    throw rejected(ProductPublicationFailure.PUBLISH_CONTRACT_CHANGED);
                // 检查已经构建的目标代际确实存在且符合任务固定的索引契约。
                publication.verifyTarget(job);
                // 分别核验已处理清单及当前目录的最低版本覆盖，防止发布遗漏或落后商品。
                verifyCoverage(job,monitor);
                // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
                monitor.check();
                // 重新检查操作主体与当前权限；权限撤销或用户变化时拒绝继续使用旧授权。
                if(!leases.permitSwitch(claim))throw rejected(ProductPublicationFailure.PUBLISH_PERMISSION_REVOKED);
                // 远程原子切换后再次检查租约，再独立观察别名确认确已指向目标代。
                publication.switchAlias(job);
                // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
                monitor.check();
                // 核验ES代际发布端口、当前已读取的重建任务快照之间的约束，条件不满足时按当前分支拒绝或处理。
                if(publication.inspect(job)!=ProductIndexPublication.AliasState.TARGET)throw rejected(ProductPublicationFailure.PUBLISH_ALIAS_CONFLICT);
            }
            // TARGET is proof that an earlier attempt switched ES. Finish even if provider settings or publisher role changed.
            // 别名已经在目标代代表之前某次尝试已切换，继续SQL对账；此时不能因设置或权限变化假装ES未切换。
            monitor.check();
            // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
            if(!leases.activate(claim))return;
            // 持续读取有界下一批，直到清单耗尽或状态不允许继续；游标检查防止重复处理同一页。
            while(true){monitor.check();
                // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
                if(leases.acknowledgeBatch(claim))return;}
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        }catch(RuntimeException e){
            // 停止监控，并仅清除由当前监控器发出的线程中断标记。
            monitor.close();
            // 仅在未失租、未被外部中断时写回失败，避免旧worker覆盖新持有者状态。
            if(!monitor.lost&&!Thread.currentThread().isInterrupted()){
                // 计算并保存固定错误码或规格码，供当前步骤的后续校验或结果组装使用。
                var code=monitor.timedOut?ProductPublicationFailure.PUBLISH_BATCH_TIMEOUT:
                        // 保留固定发布拒绝码；其他依赖异常统一归为发布依赖不可用。
                        e instanceof Rejected rejected?rejected.code:ProductPublicationFailure.PUBLISH_DEPENDENCY_UNAVAILABLE;
                // 取得deferred：保持操作尚未确定的状态，记录固定原因并安排下次对账或重试。
                boolean deferred=false;
                // 声明或传递unavailable（当日不可用次数），保持调用参数与当前业务范围一致。
                try{leases.defer(claim,code);deferred=true;}catch(RuntimeException unavailable){/* Unknown SQL outcome retains PUBLISHING for lease recovery. */}
                // 只记录固定事件、业务标识和状态/耗时，避免把原始查询、向量或底层异常正文写入日志。
                LOG.warn("product_publication_deferred jobId={} code={} transactionReturned={}",claim.job().id(),code,deferred);
            }
        // 结束监控并停止心跳，防止本批结束后继续续租。
        }finally{monitor.close();
            // 结束或取消尚未完成的异步/心跳任务，避免请求结束后继续占用资源。
            task.cancel(false);}
    }
    // 分别核验已处理清单及当前目录的最低版本覆盖，防止发布遗漏或落后商品。
    private void verifyCoverage(ProductRebuildJob job,Monitor monitor){
        // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
        if(job.processedCount()>job.maxProducts()||job.reservedEmbeddingCalls()>job.maxEmbeddingCalls()||!leases.manifestMatches(job))throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
        // 计算并保存上一页末尾的标识游标，供当前步骤的后续校验或结果组装使用。
        long cursor=0;
        // 初始化检索总数为0，后续仅在对应步骤得到确认后更新。
        int total=0;
        // 持续读取有界下一批，直到清单耗尽或状态不允许继续；游标检查防止重复处理同一页。
        while(true){
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            monitor.check();
            // 取得页码或单路结果页：按商品游标读取有界重建清单，可只读取尚未确认的条目。
            var page=leases.items(job.id(),cursor);
            // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
            if(page.isEmpty())break;
            // 计算并保存检索总数，供当前步骤的后续校验或结果组装使用。
            total+=page.size();
            // 核验检索总数、当前已读取的重建任务快照、确认的商品数量上限之间的约束，条件不满足时按当前分支拒绝或处理。
            if(total>job.maxProducts())throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
            // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
            if(!publication.covers(job,page.stream().map(i->new ProductIndexPublication.Requirement(i.productId(),i.projectedVersion(),null)).toList()))throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
            // 以本批最后商品ID推进游标，下一批只处理更大的商品标识。
            long next=page.getLast().productId();
            // 核验上一页末尾的标识游标之间的约束，条件不满足时按当前分支拒绝或处理。
            if(next<=cursor)throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
            // 将next作为上一页末尾的标识游标。
            cursor=next;
        }
        // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
        if(total!=job.processedCount())throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
        // 计算并保存上一页末尾的标识游标，供当前步骤的后续校验或结果组装使用。
        cursor=0;
        // 初始化currentRows为0，后续仅在对应步骤得到确认后更新。
        int currentRows=0;
        // New rows after READY may be present through normal dual-write; validate them without generating vectors.
        // Confirmed maxProducts caps paid backfill. The live verification pass has its own fixed 10k bound.
        // 持续读取有界下一批，直到清单耗尽或状态不允许继续；游标检查防止重复处理同一页。
        while(true){
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            monitor.check();
            // 计算并保存页码或单路结果页，供当前步骤的后续校验或结果组装使用。
            var page=catalog.publicationRequirements(cursor,20);
            // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
            if(page.isEmpty())return;
            // 当前目录独立核验最多10000行；此上限与已确认付费重建预算分开。
            currentRows+=page.size();if(currentRows>10000)throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
            // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
            if(!publication.covers(job,page.stream().map(v->new ProductIndexPublication.Requirement(v.productId(),v.version(),v.indexable())).toList()))throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
            // 以本批最后商品ID推进游标，下一批只处理更大的商品标识。
            long next=page.getLast().productId();
            // 核验上一页末尾的标识游标之间的约束，条件不满足时按当前分支拒绝或处理。
            if(next<=cursor)throw rejected(ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
            // 将next作为上一页末尾的标识游标。
            cursor=next;
        }
    }
    // 声明或传递code（固定错误码或规格码），保持调用参数与当前业务范围一致。
    private Rejected rejected(ProductPublicationFailure code){return new Rejected(code);}
    // 用固定发布错误码拒绝当前切换，避免记录底层异常正文。
    private static final class Rejected extends RuntimeException {private static final long serialVersionUID=1L;
        // 计算并保存固定错误码或规格码，供当前步骤的后续校验或结果组装使用。
        final ProductPublicationFailure code;
        // 声明或传递code（固定错误码或规格码），保持调用参数与当前业务范围一致。
        Rejected(ProductPublicationFailure code){super(code.name());
            // 保存固定错误码或规格码，供该对象后续业务步骤使用。
            this.code=code;}}
    // 监控当前租约与最长运行时间，在心跳失败时中断执行线程。
    private final class Monitor {
        // 按当前时钟与配置最长运行时间固定截止点，续租不延长本次操作的总时限。
        final ProductPublicationClaim claim;
        // 按当前时钟与配置最长运行时间固定截止点，续租不延长本次操作的总时限。
        final Thread thread;
        // 按当前时钟与配置最长运行时间固定截止点，续租不延长本次操作的总时限。
        final Instant deadline=clock.instant().plus(properties.maxBatchRunTime());
        // 声明或传递closed（监控器是否已关闭）、lost（是否已失去租约），保持调用参数与当前业务范围一致。
        boolean closed,ownInterrupt;
        // 声明或传递lost（是否已失去租约），保持调用参数与当前业务范围一致。
        volatile boolean lost,timedOut;
        // 声明或传递claim（当前任务的租约凭据）、thread（被监控的工作线程），保持调用参数与当前业务范围一致。
        Monitor(ProductPublicationClaim claim,Thread thread){this.claim=claim;
            // 保存被监控的工作线程，供该对象后续业务步骤使用。
            this.thread=thread;}
        // 周期续租；续租失败时中断业务线程，尽快阻止失去租约的任务继续远程操作。
        synchronized void tick(){if(closed)return;
            // 在心跳错误边界内续租，失败时由监控器标记失租并通知业务线程停止。
            try{renew();}catch(RuntimeException e){ownInterrupt=true;thread.interrupt();}}
        // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
        synchronized void check(){if(lost||timedOut||thread.isInterrupted())throw new IllegalStateException("Publication lease stopped.");
            // 核验最长运行时间并向SQL续租；失败后标记已失去租约。
            renew();}
        // 核验最长运行时间并向SQL续租；失败后标记已失去租约。
        void renew(){
            // 达到本批固定截止时间时标记超时并终止；续租成功不会延长执行时间上限。
            if(!clock.instant().isBefore(deadline)){timedOut=true;
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Publication time bound reached.");}
            // 在心跳错误边界内续租，失败时由监控器标记失租并通知业务线程停止。
            try{if(!leases.heartbeat(claim)){lost=true;
                    // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                    throw new IllegalStateException("Publication lease lost.");}}
            // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
            catch(RuntimeException e){lost=true;
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Publication heartbeat could not be confirmed.");}
        }
        // 停止监控，并仅清除由当前监控器发出的线程中断标记。
        synchronized void close(){closed=true;
            // 核验是否由当前监控器发出中断之间的约束，条件不满足时按当前分支拒绝或处理。
            if(ownInterrupt){Thread.interrupted();
                // 计算并保存是否由当前监控器发出中断，供当前步骤的后续校验或结果组装使用。
                ownInterrupt=false;}}
    }
}
