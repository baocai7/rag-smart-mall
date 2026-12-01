// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入ProductSearchIndexProvisioner，用于创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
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
@ConditionalOnProperty(prefix="smart-mall.search.product-cleanup",name="enabled",havingValue="true")
// 在数据库事务外执行清理任务，持续续租，删除前复核UUID、别名、权限和候选资格，再将确定结果或待复核状态写回。
public class ProductCleanupExecutor {
    // 记录固定业务事件、计数与耗时，不写原始搜索文本、向量或底层异常内容。
    private static final Logger LOG=LoggerFactory.getLogger(ProductCleanupExecutor.class);
    // 保存清理任务状态服务或仓储，由当前对象后续步骤读取。
    private final ProductCleanupTaskService tasks;
    // 保存清理候选复核服务，由当前对象后续步骤读取。
    private final ProductIndexCleanupService previews;
    // 保存ES索引身份观察端口，由当前对象后续步骤读取。
    private final ProductIndexInventory inventory;
    // 保存精确UUID索引删除端口，由当前对象后续步骤读取。
    private final ProductIndexRemoval removal;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final ProductCleanupProperties properties;
    // 保存独立续租调度器，由当前对象后续步骤读取。
    private final ScheduledExecutorService heartbeat;
    // 保存可注入时钟，由当前对象后续步骤读取。
    private final Clock clock;
    // 注入ProductCleanupExecutor所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductCleanupExecutor(ProductCleanupTaskService tasks,ProductIndexCleanupService previews,ProductIndexInventory inventory,ProductIndexRemoval removal,ProductSearchIndexProvisioner indexes,ProductCleanupProperties properties,@Qualifier("productCleanupHeartbeatScheduler")ScheduledExecutorService heartbeat,Clock clock){this.tasks=tasks;
        // 保存清理候选复核服务、ES索引身份观察端口、精确UUID索引删除端口、索引契约与代际管理服务、当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.previews=previews;
        // 保存ES索引身份观察端口、精确UUID索引删除端口、索引契约与代际管理服务、当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.inventory=inventory;
        // 保存精确UUID索引删除端口、索引契约与代际管理服务、当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.removal=removal;
        // 保存索引契约与代际管理服务、当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.indexes=indexes;
        // 保存当前功能配置、独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.properties=properties;
        // 保存独立续租调度器、可注入时钟，供该对象后续业务步骤使用。
        this.heartbeat=heartbeat;
        // 保存可注入时钟，供该对象后续业务步骤使用。
        this.clock=clock;}
    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation=Propagation.NEVER)
    // 在事务外执行已领取任务，定时续租并监控最长运行时间，结束时停止心跳。
    public void execute(ProductCleanupClaim claim){
        // 核验索引契约与代际管理服务、部署索引命名空间、当前任务的租约凭据、待等待或取消的异步任务之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!indexes.configuredContract().indexPrefix().equals(claim.task().namespace()))throw new IllegalArgumentException("Cleanup namespace does not belong to this worker.");
        // 启动独立周期心跳，避免业务网络调用阻塞时租约无人维护。
        boolean attempted=claim.task().deleteAttempts()>0;
        // 启动独立周期心跳，避免业务网络调用阻塞时租约无人维护。
        var monitor=new Monitor(claim,Thread.currentThread());
        // 启动独立周期心跳，避免业务网络调用阻塞时租约无人维护。
        var ticker=heartbeat.scheduleWithFixedDelay(monitor::tick,properties.heartbeatIntervalMs(),properties.heartbeatIntervalMs(),TimeUnit.MILLISECONDS);
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            monitor.check();
            // 计算并保存清理任务快照，供当前步骤的后续校验或结果组装使用。
            var t=claim.task();
            // 取得observed：只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
            var observed=inventory.inspect(t.index());
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            monitor.check();
            // Reconcile an already absent exact target without asking a revoked actor to authorize a new action.
            // 按本次实时观察区分目标存在与缺失，再应用相应身份核验或对账路径。
            if(!observed.present()){tasks.complete(claim,ProductIndexRemoval.Result.ABSENT_CONFIRMED);
                // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
                return;}
            // 核对目标仍是原授权UUID且未挂接受保护别名，避免同名索引重建后误操作新实例。
            if(!t.indexUuid().equals(observed.indexUuid())){tasks.reviewRequired(claim,ProductCleanupFailure.INDEX_IDENTITY_OR_ALIAS_CHANGED);
                // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
                return;}
            // 取得review：以保存的授权者身份复核当前清理资格，不复用过期权限。
            var review=previews.reviewForActor(t.authorizedBy(),t.sourceJobId());
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            monitor.check();
            // 核验从MySQL核验通过的商品卡片表之间的约束，条件不满足时按当前分支拒绝或处理。
            if(!review.candidate().eligible()){tasks.reviewRequired(claim,ProductCleanupFailure.CANDIDATE_NO_LONGER_ELIGIBLE);
                // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
                return;}
            // 重新检查操作主体与当前权限；权限撤销或用户变化时拒绝继续使用旧授权。
            if(!tasks.permit(claim,review))return;
            // 取得attempted：在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            attempted=true;
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            monitor.check();
            // 取得当前业务处理结果：对精确物理索引及UUID进行最后身份防护，删除后重新观察确认缺失。
            var result=removal.remove(t.index(),t.indexUuid());
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            monitor.check();
            // 只在租约仍有效时确认任务结果并清除租约状态。
            tasks.complete(claim,result);
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        }catch(RuntimeException e){
            // 停止监控，并仅清除由当前监控器发出的线程中断标记。
            monitor.close();
            // 仅在未失租、未被外部中断时写回失败，避免旧worker覆盖新持有者状态。
            if(!monitor.lost&&!Thread.currentThread().isInterrupted()){
                // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
                try{
                    // 核验捕获到的内部异常之间的约束，条件不满足时按当前分支拒绝或处理。
                    if(e instanceof ProductIndexRemoval.Protected)tasks.reviewRequired(claim,ProductCleanupFailure.INDEX_IDENTITY_OR_ALIAS_CHANGED);
                    // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
                    else if(e instanceof ApiException api&&api.errorCode()==ErrorCode.ACCESS_DENIED)tasks.reviewRequired(claim,ProductCleanupFailure.PERMISSION_REVOKED);
                    // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
                    else if(e instanceof ApiException api&&(api.errorCode()==ErrorCode.RESOURCE_NOT_FOUND||api.errorCode()==ErrorCode.STATE_CONFLICT))tasks.reviewRequired(claim,ProductCleanupFailure.CANDIDATE_NO_LONGER_ELIGIBLE);
                    // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
                    else tasks.defer(claim,monitor.timedOut?ProductCleanupFailure.WORKER_TIMEOUT:attempted?ProductCleanupFailure.DELETE_OUTCOME_UNKNOWN:ProductCleanupFailure.DEPENDENCY_UNAVAILABLE);
                // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
                }catch(RuntimeException unavailable){LOG.warn("product_cleanup_state_unconfirmed taskId={}",claim.task().id());}
            }
        // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
        }finally{monitor.close();
            // 结束或取消尚未完成的异步/心跳任务，避免请求结束后继续占用资源。
            ticker.cancel(false);}
    }
    // 监控当前租约与最长运行时间，在心跳失败时中断执行线程。
    private final class Monitor{
        // 按当前时钟与配置最长运行时间固定截止点，续租不延长本次操作的总时限。
        final ProductCleanupClaim claim;
        // 按当前时钟与配置最长运行时间固定截止点，续租不延长本次操作的总时限。
        final Thread thread;
        // 按当前时钟与配置最长运行时间固定截止点，续租不延长本次操作的总时限。
        final Instant deadline=clock.instant().plus(properties.maxRunTime());
        // 声明或传递closed（监控器是否已关闭）、lost（是否已失去租约），保持调用参数与当前业务范围一致。
        boolean closed,ownInterrupt;
        // 声明或传递lost（是否已失去租约），保持调用参数与当前业务范围一致。
        volatile boolean lost,timedOut;
        // 声明或传递c（清理命令或凭据）、t（清理任务快照），保持调用参数与当前业务范围一致。
        Monitor(ProductCleanupClaim c,Thread t){claim=c;
            // 计算并保存被监控的工作线程，供当前步骤的后续校验或结果组装使用。
            thread=t;}
        // 周期续租；续租失败时中断业务线程，尽快阻止失去租约的任务继续远程操作。
        synchronized void tick(){if(closed)return;
            // 在心跳错误边界内续租，失败时由监控器标记失租并通知业务线程停止。
            try{renew();}catch(RuntimeException e){ownInterrupt=true;thread.interrupt();}}
        // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
        synchronized void check(){if(lost||timedOut||thread.isInterrupted())throw new IllegalStateException("Cleanup execution stopped.");
            // 核验最长运行时间并向SQL续租；失败后标记已失去租约。
            renew();}
        // 核验最长运行时间并向SQL续租；失败后标记已失去租约。
        void renew(){if(!clock.instant().isBefore(deadline)){timedOut=true;
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Cleanup deadline reached.");}try{if(!tasks.heartbeat(claim)){lost=true;
                    // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                    throw new IllegalStateException("Cleanup lease lost.");}}catch(RuntimeException e){lost=true;
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Cleanup heartbeat could not be confirmed.");}}
        // 停止监控，并仅清除由当前监控器发出的线程中断标记。
        synchronized void close(){closed=true;
            // 核验是否由当前监控器发出中断之间的约束，条件不满足时按当前分支拒绝或处理。
            if(ownInterrupt){Thread.interrupted();
                // 计算并保存是否由当前监控器发出中断，供当前步骤的后续校验或结果组装使用。
                ownInterrupt=false;}}
    }
}
