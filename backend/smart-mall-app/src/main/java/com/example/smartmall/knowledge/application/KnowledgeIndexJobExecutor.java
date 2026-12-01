// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 EmbeddingDimensionMismatchException：文本向量化端口、带下标的向量结果及故障分类。
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
// 引入 EmbeddingQuotaExhaustedException：文本向量化端口、带下标的向量结果及故障分类。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入 EmbeddingUnavailableException：文本向量化端口、带下标的向量结果及故障分类。
import com.example.smartmall.embedding.domain.EmbeddingUnavailableException;
// 引入 KnowledgeIndexJobClaim：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
// 引入 KnowledgeIndexStage：定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
// 引入 KnowledgeIndexReadAliasPort：知识索引写入、验证和读别名协作端口。
import com.example.smartmall.shared.indexing.KnowledgeIndexReadAliasPort;
// 引入 RateLimitException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.RateLimitException;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Clock：UTC 时间、时长和租约截止时间计算。
import java.time.Clock;
// 引入 Instant：UTC 时间、时长和租约截止时间计算。
import java.time.Instant;
// 引入 ScheduledExecutorService：线程调度、心跳与并发控制。
import java.util.concurrent.ScheduledExecutorService;
// 引入 TimeUnit：线程调度、心跳与并发控制。
import java.util.concurrent.TimeUnit;
// 引入 Logger：业务日志记录。
import org.slf4j.Logger;
// 引入 LoggerFactory：业务日志记录。
import org.slf4j.LoggerFactory;
// 引入 Qualifier：Qualifier 提供的类型或方法支持。
import org.springframework.beans.factory.annotation.Qualifier;
// 引入 ConditionalOnProperty：按配置开关选择组件实现。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

/** Runs external work outside transactions, retaining a unique renewable lease throughout. */
// 注册由 Spring 注入的业务服务。
@Service
// 只在指定配置开关匹配时启用当前实现。
@ConditionalOnProperty(prefix = "smart-mall.knowledge.index-worker", name = "enabled", havingValue = "true")
// 在事务外串联解析、向量索引、读别名及结果提交，独立心跳续租并限制单次执行时长。
public class KnowledgeIndexJobExecutor {
    // 计算并保存 LOG（本类日志记录器）：LoggerFactory.getLogger(KnowledgeIndexJobExecutor.class)。
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeIndexJobExecutor.class);
    // 声明或接收 leases：任务领取与续租服务。
    private final KnowledgeIndexJobWorkerService leases;
    // 声明或接收 parser：文档解析器。
    private final KnowledgeParseWorkerService parser;
    // 声明或接收 embeddings：知识向量与索引处理服务。
    private final KnowledgeEmbeddingWorkerService embeddings;
    // 声明或接收 stages：任务阶段持久化服务。
    private final KnowledgeIndexJobStageService stages;
    // 声明或接收 completion：索引结果登记与终态服务。
    private final KnowledgeIndexJobCompletionService completion;
    // 声明或接收 alias：知识索引读别名管理端口。
    private final KnowledgeIndexReadAliasPort alias;
    // 声明或接收 heartbeatScheduler：独立心跳调度器。
    private final ScheduledExecutorService heartbeatScheduler;
    // 声明或接收 properties：模块运行配置。
    private final KnowledgeIndexWorkerProperties properties;
    // 声明或接收 clock：可替换的时间来源。
    private final Clock clock;

    // 构造KnowledgeIndexJobExecutor，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeIndexJobExecutor(KnowledgeIndexJobWorkerService leases,
            // 声明或接收 parser：文档解析器；embeddings：知识向量与索引处理服务。
            KnowledgeParseWorkerService parser, KnowledgeEmbeddingWorkerService embeddings,
            // 声明或接收 stages：任务阶段持久化服务；completion：索引结果登记与终态服务。
            KnowledgeIndexJobStageService stages, KnowledgeIndexJobCompletionService completion,
            // 声明或接收 alias：知识索引读别名管理端口。
            KnowledgeIndexReadAliasPort alias,
            // 选择具名调度器或依赖，避免使用错误线程池。
            @Qualifier("knowledgeIndexHeartbeatScheduler") ScheduledExecutorService heartbeatScheduler,
            // 声明或接收 properties：模块运行配置；clock：可替换的时间来源。
            KnowledgeIndexWorkerProperties properties, Clock clock) {
        // 保存构造依赖：任务领取与续租服务。
        this.leases = leases;
        // 保存构造依赖：文档解析器。
        this.parser = parser;
        // 保存构造依赖：知识向量与索引处理服务。
        this.embeddings = embeddings;
        // 保存构造依赖：任务阶段持久化服务。
        this.stages = stages;
        // 保存构造依赖：索引结果登记与终态服务。
        this.completion = completion;
        // 保存构造依赖：知识索引读别名管理端口。
        this.alias = alias;
        // 保存构造依赖：独立心跳调度器。
        this.heartbeatScheduler = heartbeatScheduler;
        // 保存构造依赖：模块运行配置。
        this.properties = properties;
        // 保存构造依赖：可替换的时间来源。
        this.clock = clock;
    }

    // 要求当前不在事务中，避免对象存储、向量或索引调用占用数据库长事务。
    @Transactional(propagation = Propagation.NEVER)
    // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
    public void execute(KnowledgeIndexJobClaim claim, String workerId) {
        // 建立 monitor（当前任务租约监控器）：LeaseMonitor 数据。
        var monitor = new LeaseMonitor(claim, workerId, Thread.currentThread());
        // 计算并保存 heartbeat（周期续租任务）：heartbeatScheduler.scheduleWithFixedDelay(monitor::tick（独立心跳调度器、当前任务租约监控器）。
        var heartbeat = heartbeatScheduler.scheduleWithFixedDelay(monitor::tick,
                // 使用 模块运行配置 的 heartbeatIntervalMs 处理当前参数，结果用于本段串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
                properties.heartbeatIntervalMs(), properties.heartbeatIntervalMs(), TimeUnit.MILLISECONDS);
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 在关键外部操作前后检查取消、超时及租约状态并续租。
            monitor.check();
            // 计算并保存 current（本次读取的当前状态）：本 worker 持有的任务领取凭据。
            var current = claim;
            // 根据索引流水线阶段判断是否进入本分支（claim.stage() == KnowledgeIndexStage.PENDING || claim.stage() == KnowledgeIndexStage.PARSE)）。
            if (claim.stage() == KnowledgeIndexStage.PENDING || claim.stage() == KnowledgeIndexStage.PARSE) {
                // 计算并保存 parsed（解析结果）：在有效领取凭据下处理当前 worker 对应的知识索引阶段。
                var parsed = parser.process(claim, workerId);
                // 根据解析结果判断是否进入本分支（!"INDEXING".equals(parsed.versionStatus()))）。
                if (!"INDEXING".equals(parsed.versionStatus())) {
                    // 返回; // Parse failure/review already recorded its own terminal state.（捕获的失败、当前持久化状态）。
                    return; // Parse failure/review already recorded its own terminal state.
                }
                // 更新 current（本次读取的当前状态）为一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
                current = new KnowledgeIndexJobClaim(claim.id(), claim.jobNo(), claim.versionId(),
                        // 传入本 worker 持有的任务领取凭据的已消耗的重试次数，供当前对象映射或边界校验使用。
                        KnowledgeIndexStage.SPLIT, claim.retryCount(), claim.leaseUntil());
            }
            // 在关键外部操作前后检查取消、超时及租约状态并续租。
            monitor.check();
            // 计算并保存 result（本次处理结果）：在有效领取凭据下处理当前 worker 对应的知识索引阶段。
            var result = embeddings.process(current, workerId, monitor::check);
            // 在关键外部操作前后检查取消、超时及租约状态并续租。
            monitor.check();
            // 根据本次处理结果判断是否进入本分支（result.stage() == KnowledgeIndexStage.VERIFY)）。
            if (result.stage() == KnowledgeIndexStage.VERIFY) {
                // 校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
                stages.advance(claim.id(), workerId, KnowledgeIndexStage.VERIFY,
                        // 声明 95，承载当前方法或结果结构的对应业务数据。
                        KnowledgeIndexStage.SWITCH_ALIAS, 95);
            }
            // 根据本次处理结果判断是否进入本分支（result.stage() != KnowledgeIndexStage.SWITCH_ALIAS)）。
            else if (result.stage() != KnowledgeIndexStage.SWITCH_ALIAS) {
                // 中止无法保证状态一致的处理。
                throw new IllegalStateException("Knowledge indexing did not reach verification.");
            }
            // 计算并保存 indexVersion（可读索引版本）：确保已验证物理索引能从知识读别名访问并返回索引版本。
            int indexVersion = alias.ensureReadable(result.physicalIndex());
            // 在关键外部操作前后检查取消、超时及租约状态并续租。
            monitor.check();
            // 验证索引版本有效后，在租约保护下提交索引任务成功终态。
            completion.succeed(claim, workerId, indexVersion);
            // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
            LOG.info("knowledge_index_job_succeeded jobId={} versionId={} chunks={}",
                    // 传入本 worker 持有的任务领取凭据的记录标识，供当前对象映射或边界校验使用。
                    claim.id(), claim.versionId(), result.chunkCount());
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (RuntimeException exception) {
            // 关闭租约监控并清除其自身中断标记。
            monitor.close();
            // 计算并保存 dependencyUnavailable（是否属于可按预算重试的依赖故障）：exception instanceof EmbeddingUnavailableException（本次捕获的异常）。
            boolean dependencyUnavailable = exception instanceof EmbeddingUnavailableException
                    // 根据本次捕获的异常判断是否进入本分支（exception instanceof ApiException apiException）；此项与上方条件共同决定是否允许继续。
                    || exception instanceof ApiException apiException
                    // 根据稳定业务错误码判断是否进入本分支（apiException.errorCode() == ErrorCode.DEPENDENCY_UNAVAILABLE;）；此项与上方条件共同决定是否允许继续。
                    && apiException.errorCode() == ErrorCode.DEPENDENCY_UNAVAILABLE;
            // 计算并保存 code（业务编码或错误码）：monitor.timedOut ? "KNOWLEDGE_INDEX_TIMEOUT"（当前任务租约监控器、是否超过单次执行时限）。
            String code = monitor.timedOut ? "KNOWLEDGE_INDEX_TIMEOUT"
                    // 为当前构造或调用提供本次捕获的异常。
                    : exception instanceof RateLimitException ? "MODEL_DAILY_CALL_LIMIT"
                    // 为当前构造或调用提供本次捕获的异常。
                    : exception instanceof EmbeddingQuotaExhaustedException ? "MODEL_QUOTA_EXHAUSTED"
                    // 为当前构造或调用提供本次捕获的异常。
                    : exception instanceof EmbeddingDimensionMismatchException ? "EMBEDDING_DIMENSION_MISMATCH"
                    // 为当前构造或调用提供本次捕获的异常。
                    : exception instanceof EmbeddingUnavailableException ? "EMBEDDING_UNAVAILABLE"
                    // 为当前构造或调用提供是否属于可按预算重试的依赖故障。
                    : dependencyUnavailable ? "KNOWLEDGE_DEPENDENCY_UNAVAILABLE"
                    // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                    : "KNOWLEDGE_INDEX_FAILED";
            // 检查是否失去任务所有权，失去租约后不得提交结果。
            if (!monitor.lostLease) {
                // Clear only the interrupt sent by our monitor before attempting JDBC cleanup.
                // 只清除租约监控自身发出的中断，以便安全提交受保护的失败收尾。
                monitor.clearOwnInterrupt();
                // 计算并保存 recorded（recorded）：dependencyUnavailable && !monitor.timedOut（是否属于可按预算重试的依赖故障、当前任务租约监控器、是否超过单次执行时限）。
                boolean recorded = dependencyUnavailable && !monitor.timedOut
                        // 按共享预算安排依赖故障退避重试，预算用尽则进入失败终态。
                        ? completion.retryAfterDependencyFailure(claim, workerId, code)
                        // 在当前状态和租约约束下登记处理失败。
                        : completion.fail(claim, workerId, code);
                // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
                LOG.warn("knowledge_index_job_failed jobId={} errorCode={} recorded={}", claim.id(), code, recorded);
            }
            // 进入与前述条件相反的处理路径，按此分支的状态约束继续。
            else {
                // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
                LOG.warn("knowledge_index_job_lease_lost jobId={}", claim.id());
            }
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally {
            // 关闭租约监控并清除其自身中断标记。
            monitor.close();
            // 取消当前执行创建的周期心跳任务。
            heartbeat.cancel(false);
        }
    }

    // 独立心跳与工作线程共享的租约监控，处理超时、失租约及自身中断。
    private final class LeaseMonitor {
        // 声明或接收 claim：本 worker 持有的任务领取凭据。
        private final KnowledgeIndexJobClaim claim;
        // 声明或接收 workerId：本次领取任务的唯一 worker 标识。
        private final String workerId;
        // 声明或接收 worker：实际处理索引的线程。
        private final Thread worker;
        // 计算并保存 deadline（本次执行的最长允许结束时间）：clock.instant().plus(properties.maxRunTime())（可替换的时间来源、模块运行配置）。
        private final Instant deadline = clock.instant().plus(properties.maxRunTime());
        // 声明或接收 closed：租约监控是否关闭。
        private boolean closed;
        // 声明或接收 lostLease：是否已经失去任务租约。
        private volatile boolean lostLease;
        // 声明或接收 timedOut：是否超过单次执行时限。
        private volatile boolean timedOut;
        // 声明或接收 interruptedByMonitor：是否由租约监控发出了线程中断。
        private boolean interruptedByMonitor;

        // 构造LeaseMonitor，保存依赖或校验数据快照，供后续业务处理使用。
        private LeaseMonitor(KnowledgeIndexJobClaim claim, String workerId, Thread worker) {
            // 保存构造依赖：本 worker 持有的任务领取凭据。
            this.claim = claim;
            // 保存构造依赖：本次领取任务的唯一 worker 标识。
            this.workerId = workerId;
            // 保存构造依赖：实际处理索引的线程。
            this.worker = worker;
        }

        // 心跳线程定期续租；超时或续租失败时中断工作线程。
        synchronized void tick() {
            // 根据租约监控是否关闭判断是否进入本分支（closed) return;）。
            if (closed) return;
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try {
                // 检查单次运行截止时间后续租，失败标记本 worker 已失去所有权。
                renew();
            }
            // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
            catch (RuntimeException exception) {
                // 区分执行超时与租约丢失，避免旧 worker 改写状态。
                if (!timedOut) lostLease = true;
                // 更新 interruptedByMonitor（是否由租约监控发出了线程中断）为成立。
                interruptedByMonitor = true;
                // 中断正在执行的工作线程，阻止丢失租约后继续调用依赖。
                worker.interrupt();
            }
        }

        // 在关键外部操作前后检查取消、超时及租约状态并续租。
        synchronized void check() {
            // 工作线程取消、租约失效或超时时停止后续写入。
            if (lostLease || timedOut || worker.isInterrupted()) {
                // 中止无法保证状态一致的处理。
                throw new IllegalStateException("Knowledge indexing was cancelled or its lease was lost.");
            }
            // 检查单次运行截止时间后续租，失败标记本 worker 已失去所有权。
            renew();
        }

        // 检查单次运行截止时间后续租，失败标记本 worker 已失去所有权。
        private void renew() {
            // 到达单次最长运行时限即停止处理。
            if (!clock.instant().isBefore(deadline)) {
                // 更新 timedOut（是否超过单次执行时限）为成立。
                timedOut = true;
                // 中止无法保证状态一致的处理。
                throw new IllegalStateException("Knowledge indexing exceeded its time limit.");
            }
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try {
                // 传入任务领取与续租服务的周期续租任务，供当前对象映射或边界校验使用。
                leases.heartbeat(claim.id(), workerId);
            }
            // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
            catch (RuntimeException exception) {
                // 更新 lostLease（是否已经失去任务租约）为成立。
                lostLease = true;
                // 向上层传播本次失败，避免报告业务成功。
                throw exception;
            }
        }

        // 只清除租约监控自身发出的中断，以便安全提交受保护的失败收尾。
        synchronized void clearOwnInterrupt() {
            // 根据是否由租约监控发出了线程中断判断是否进入本分支（interruptedByMonitor)）。
            if (interruptedByMonitor) {
                // 使用 Thread 的 interrupted 处理当前参数，结果用于本段只清除租约监控自身发出的中断，以便安全提交受保护的失败收尾。
                Thread.interrupted();
                // 更新 interruptedByMonitor（是否由租约监控发出了线程中断）为不成立。
                interruptedByMonitor = false;
            }
        }

        // 关闭租约监控并清除其自身中断标记。
        synchronized void close() {
            // 更新 closed（租约监控是否关闭）为成立。
            closed = true;
            // 只清除租约监控自身发出的中断，以便安全提交受保护的失败收尾。
            clearOwnInterrupt();
        }
    }
}
