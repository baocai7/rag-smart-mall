// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入ProductIndexFailure，用于增量索引允许持久化的错误码，并明确哪些故障可以自动重试。
import com.example.smartmall.search.domain.ProductIndexFailure;
// 引入ProductOutboxClaim，用于商品增量事件领取凭据，随机租约令牌区分同名worker的不同领取批次，防止过期持有者确认结果。
import com.example.smartmall.search.domain.ProductOutboxClaim;
// 引入Clock，表达UTC业务时间、日期范围或持续时间。
import java.time.Clock;
// 引入Instant，表达UTC业务时间、日期范围或持续时间。
import java.time.Instant;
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
@ConditionalOnProperty(prefix = "smart-mall.search.product-worker", name = "enabled", havingValue = "true")
// 执行已领取的增量索引任务，通过独立心跳续租和最长运行时间监控中断失去租约的工作线程。
public class ProductOutboxJobExecutor {
    // 记录固定业务事件、计数与耗时，不写原始搜索文本、向量或底层异常内容。
    private static final Logger LOG = LoggerFactory.getLogger(ProductOutboxJobExecutor.class);
    // 保存带隔离令牌的任务租约服务，由当前对象后续步骤读取。
    private final ProductOutboxLeaseService leases;
    // 保存商品增量事件执行服务，由当前对象后续步骤读取。
    private final ProductOutboxWorkerService worker;
    // 保存后台调度线程池，由当前对象后续步骤读取。
    private final ScheduledExecutorService scheduler;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final ProductOutboxWorkerProperties properties;
    // 保存可注入时钟，由当前对象后续步骤读取。
    private final Clock clock;

    // 注入ProductOutboxJobExecutor所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductOutboxJobExecutor(ProductOutboxLeaseService leases, ProductOutboxWorkerService worker,
            // 明确选择当前用途的线程池，避免搜索执行与任务续租互相阻塞。
            @Qualifier("productOutboxHeartbeatScheduler") ScheduledExecutorService scheduler,
            // 声明或传递properties（当前功能配置）、clock（可注入时钟），保持调用参数与当前业务范围一致。
            ProductOutboxWorkerProperties properties, Clock clock) {
        // 保存带隔离令牌的任务租约服务，供该对象后续业务步骤使用。
        this.leases = leases;
        // 保存商品增量事件执行服务，供该对象后续业务步骤使用。
        this.worker = worker;
        // 保存后台调度线程池，供该对象后续业务步骤使用。
        this.scheduler = scheduler;
        // 保存当前功能配置，供该对象后续业务步骤使用。
        this.properties = properties;
        // 保存可注入时钟，供该对象后续业务步骤使用。
        this.clock = clock;
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 在事务外执行已领取任务，定时续租并监控最长运行时间，结束时停止心跳。
    public void execute(ProductOutboxClaim claim, String owner) {
        // 将LeaseMonitor对象作为当前任务的心跳和截止时间监控器。
        var monitor = new LeaseMonitor(claim, owner, Thread.currentThread());
        // 初始化独立续租调度器为null，后续仅在对应步骤得到确认后更新。
        ScheduledFuture<?> heartbeat = null;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 启动独立周期心跳，避免业务网络调用阻塞时租约无人维护。
            heartbeat = scheduler.scheduleWithFixedDelay(monitor::tick, properties.heartbeatIntervalMs(),
                    // 传递续租间隔毫秒数，用于当前结果组装或下一步核验。
                    properties.heartbeatIntervalMs(), TimeUnit.MILLISECONDS);
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            monitor.check();
            // 取得当前业务处理结果：以最新目录事实处理一个商品事件，写入后在租约保护下确认，固定执行故障写回任务状态。
            var result = worker.process(claim, owner, monitor::check);
            // 只记录固定事件、业务标识和状态/耗时，避免把原始查询、向量或底层异常正文写入日志。
            LOG.info("product_outbox_job_finished jobId={} status={}", claim.jobId(), result.status());
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        } catch (RuntimeException exception) {
            // 停止监控，并仅清除由当前监控器发出的线程中断标记。
            monitor.close();
            // 仅在未失租、未被外部中断时写回失败，避免旧worker覆盖新持有者状态。
            if (!monitor.lostLease && !Thread.currentThread().isInterrupted()) {
                // 计算并保存固定任务失败原因，供当前步骤的后续校验或结果组装使用。
                ProductIndexFailure failure = monitor.timedOut
                        // 只有监控明确超时才记录WORKER_TIMEOUT，其他未分类执行错误记INDEX_UNAVAILABLE。
                        ? ProductIndexFailure.WORKER_TIMEOUT : ProductIndexFailure.INDEX_UNAVAILABLE;
                // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
                try {
                    // 在当前租约仍有效时记录固定失败原因，并按已有策略安排重试或终止任务。
                    leases.fail(claim, owner, failure);
                    // 只记录固定事件、业务标识和状态/耗时，避免把原始查询、向量或底层异常正文写入日志。
                    LOG.warn("product_outbox_job_failed jobId={} code={}", claim.jobId(), failure.name());
                // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
                } catch (RuntimeException noLongerOwned) {
                    // 只记录固定事件、业务标识和状态/耗时，避免把原始查询、向量或底层异常正文写入日志。
                    LOG.warn("product_outbox_job_failure_unconfirmed jobId={}", claim.jobId());
                }
            // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
            } else {
                // 只记录固定事件、业务标识和状态/耗时，避免把原始查询、向量或底层异常正文写入日志。
                LOG.warn("product_outbox_job_lease_lost jobId={}", claim.jobId());
            }
        // 无论本次成功或失败都执行清理，停止遗留异步任务、心跳或恢复日志上下文。
        } finally {
            // 停止监控，并仅清除由当前监控器发出的线程中断标记。
            monitor.close();
            // 只对已成功提交的异步任务执行取消，避免结束后仍占用检索资源。
            if (heartbeat != null) heartbeat.cancel(false);
        }
    }

    // 监控增量worker租约与截止时间，区分监控器自己产生的中断。
    private final class LeaseMonitor {
        // 保存当前任务的租约凭据，由当前对象后续步骤读取。
        private final ProductOutboxClaim claim;
        // 保存租约持有worker标识，由当前对象后续步骤读取。
        private final String owner;
        // 保存执行业务的线程，由当前对象后续步骤读取。
        private final Thread workerThread;
        // 按当前时钟与配置最长运行时间固定截止点，续租不延长本次操作的总时限。
        private final Instant deadline = clock.instant().plus(properties.maxRunTime());
        // 保存监控器是否已关闭，由当前对象后续步骤读取。
        private boolean closed;
        // 保存是否由心跳监控发出中断，由当前对象后续步骤读取。
        private boolean interruptedByMonitor;
        // 保存是否已失去租约，由当前对象后续步骤读取。
        private volatile boolean lostLease;
        // 保存是否已超过最长执行时间，由当前对象后续步骤读取。
        private volatile boolean timedOut;

        // 声明或传递claim（当前任务的租约凭据）、owner（租约持有worker标识）、workerThread（执行业务的线程），保持调用参数与当前业务范围一致。
        LeaseMonitor(ProductOutboxClaim claim, String owner, Thread workerThread) {
            // 保存当前任务的租约凭据、租约持有worker标识、执行业务的线程，供该对象后续业务步骤使用。
            this.claim = claim;
            // 保存租约持有worker标识、执行业务的线程，供该对象后续业务步骤使用。
            this.owner = owner;
            // 保存执行业务的线程，供该对象后续业务步骤使用。
            this.workerThread = workerThread;
        }

        // 周期续租；续租失败时中断业务线程，尽快阻止失去租约的任务继续远程操作。
        synchronized void tick() {
            // 监控已关闭或已确认租约/时间失效时不再续租，避免任务结束后继续触碰状态。
            if (closed || lostLease || timedOut) return;
            // 周期回调尝试续租，错误分支负责中断真正的业务线程。
            try { renew(); }
            // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
            catch (RuntimeException exception) {
                // 初始化是否由心跳监控发出中断为true，后续仅在对应步骤得到确认后更新。
                interruptedByMonitor = true;
                // 通知业务线程停止远程或后续数据库动作，避免租约过期后继续工作。
                workerThread.interrupt();
            }
        }

        // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
        synchronized void check() {
            // 租约失效、超过截止时间或线程中断时停止后续操作，防止过期worker继续提交。
            if (lostLease || timedOut || workerThread.isInterrupted()) throw cancelled();
            // 核验最长运行时间并向SQL续租；失败后标记已失去租约。
            renew();
        }

        // 核验最长运行时间并向SQL续租；失败后标记已失去租约。
        private void renew() {
            // 达到本批固定截止时间时标记超时并终止；续租成功不会延长执行时间上限。
            if (!clock.instant().isBefore(deadline)) { timedOut = true;
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw cancelled(); }
            // 续租由独立短事务提交；失败后标记失租，不能继续确认结果。
            try { leases.heartbeat(claim, owner); }
            // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
            catch (RuntimeException exception) { lostLease = true;
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw cancelled(); }
        }

        // 返回固定的租约或截止时间结束错误，终止当前任务执行。
        private IllegalStateException cancelled() { return new IllegalStateException("Product worker lease or deadline ended."); }

        // 停止监控，并仅清除由当前监控器发出的线程中断标记。
        synchronized void close() {
            // 初始化监控器是否已关闭为true，后续仅在对应步骤得到确认后更新。
            closed = true;
            // 核验是否由心跳监控发出中断之间的约束，条件不满足时按当前分支拒绝或处理。
            if (interruptedByMonitor) { Thread.interrupted();
                // 计算并保存是否由心跳监控发出中断，供当前步骤的后续校验或结果组装使用。
                interruptedByMonitor = false; }
        }
    }
}
