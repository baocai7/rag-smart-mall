// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：JUnit 测试生命周期与场景标记。
import static org.junit.jupiter.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;

// 引入 EmbeddingQuotaExhaustedException：文本向量化端口、带下标的向量结果及故障分类。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入 EmbeddingUnavailableException：文本向量化端口、带下标的向量结果及故障分类。
import com.example.smartmall.embedding.domain.EmbeddingUnavailableException;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 *：知识模块业务服务与内部结果类型。
import com.example.smartmall.knowledge.application.*;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 KnowledgeIndexReadAliasPort：知识索引写入、验证和读别名协作端口。
import com.example.smartmall.shared.indexing.KnowledgeIndexReadAliasPort;
// 引入 *：UTC 时间、时长和租约截止时间计算。
import java.time.*;
// 引入 *：线程调度、心跳与并发控制。
import java.util.concurrent.*;
// 引入 AtomicReference：线程调度、心跳与并发控制。
import java.util.concurrent.atomic.AtomicReference;
// 引入 AfterEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.AfterEach;
// 引入 BeforeEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证在事务外串联解析、向量索引、读别名及结果提交，独立心跳续租并限制单次执行时长的正常路径、边界与失败保护。
class KnowledgeIndexJobExecutorTests {
    // 创建 leases 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeIndexJobWorkerService leases = mock(KnowledgeIndexJobWorkerService.class);
    // 创建 parser 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeParseWorkerService parser = mock(KnowledgeParseWorkerService.class);
    // 创建 embeddings 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeEmbeddingWorkerService embeddings = mock(KnowledgeEmbeddingWorkerService.class);
    // 创建 stages 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeIndexJobStageService stages = mock(KnowledgeIndexJobStageService.class);
    // 创建 completion 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeIndexJobCompletionService completion = mock(KnowledgeIndexJobCompletionService.class);
    // 创建 alias 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeIndexReadAliasPort alias = mock(KnowledgeIndexReadAliasPort.class);
    // 创建 timer 的模拟依赖，用于限定外部交互和故障。
    private final ScheduledExecutorService timer = mock(ScheduledExecutorService.class);
    // 创建 future 的模拟依赖，用于限定外部交互和故障。
    private final ScheduledFuture<?> future = mock(ScheduledFuture.class);
    // 建立 now（当前 UTC 时间）：AtomicReference 数据。
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-10-19T05:00:00Z"));
    // 创建 clock 的模拟依赖，用于限定外部交互和故障。
    private final Clock clock = mock(Clock.class);
    // 计算并保存 claim（本 worker 持有的任务领取凭据）：claim(KnowledgeIndexStage.SPLIT)（本 worker 持有的任务领取凭据）。
    private final KnowledgeIndexJobClaim claim = claim(KnowledgeIndexStage.SPLIT);
    // 建立 tick（tick）：AtomicReference 数据。
    private final AtomicReference<Runnable> tick = new AtomicReference<>();
    // 声明或接收 executor：任务执行器。
    private KnowledgeIndexJobExecutor executor;

    // 每个测试前建立本场景独立初始状态。
    @BeforeEach
    // 为每个测试建立互相隔离的模拟依赖和有效默认样本。
    void setUp() {
        // 模拟 可替换的时间来源的 instant 调用；按当前测试回调模拟处理中状态变化。
        when(clock.instant()).thenAnswer(call -> now.get());
        // 模拟 tick的 set 调用。
        doAnswer(call -> { tick.set(call.getArgument(0)); return future; })
                // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
                .when(timer).scheduleWithFixedDelay(any(Runnable.class), anyLong(), anyLong(), any());
        // 更新 executor（任务执行器）为KnowledgeIndexJobExecutor 数据。
        executor = new KnowledgeIndexJobExecutor(leases, parser, embeddings, stages, completion,
                // 构造KnowledgeIndexWorkerProperties，保存依赖或校验数据快照，供后续业务处理使用。
                alias, timer, new KnowledgeIndexWorkerProperties(), clock);
    }

    // 每个测试后恢复本用例改动的状态。
    @AfterEach
    // 清除测试自身引起的线程中断，隔离后续用例。
    void clearInterrupt() {
        // 使用 Thread 的 interrupted 处理当前参数，结果用于本段业务约束校验。
        Thread.interrupted();
    }

    // 标记独立业务场景测试。
    @Test
    // 验证执行器按解析、向量索引、读别名和最终提交顺序完成处理。
    void connectsParseEmbeddingAliasAndCompletionInOrder() {
        // 模拟 在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        when(parser.process(any(), eq("worker"))).thenReturn(
                // 提供当前测试或业务映射需要的具体数据样本：解析后状态及页数和字符统计。
                new KnowledgeParseWorkerService.ParseWorkerResult("INDEXING", 2, 100));
        // 模拟 在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        when(embeddings.process(any(), eq("worker"), any())).thenAnswer(call -> {
            // 读取待断言业务调用提供的 getArgument 值，供当前校验或结果映射使用。
            assertEquals(KnowledgeIndexStage.SPLIT, ((KnowledgeIndexJobClaim) call.getArgument(0)).stage());
            // 读取待断言业务调用提供的 getArgument 值，供当前校验或结果映射使用。
            ((Runnable) call.getArgument(2)).run();
            // 返回verified(KnowledgeIndexStage.VERIFY)。
            return verified(KnowledgeIndexStage.VERIFY);
        }
        );
        // 模拟 确保已验证物理索引能从知识读别名访问并返回索引版本；本场景返回 1。
        when(alias.ensureReadable("test_knowledge_chunk_v1")).thenReturn(1);
        // 计算并保存 pending（pending）：claim(KnowledgeIndexStage.PENDING)（本 worker 持有的任务领取凭据）。
        var pending = claim(KnowledgeIndexStage.PENDING);
        // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        executor.execute(pending, "worker");
        // 计算并保存 order（order）：inOrder(parser, embeddings, stages, alias, completion)（文档解析器、知识向量与索引处理服务、任务阶段持久化服务）。
        var order = inOrder(parser, embeddings, stages, alias, completion);
        // 确认按顺序调用：在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        order.verify(parser).process(pending, "worker");
        // 确认按顺序调用：在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        order.verify(embeddings).process(any(), eq("worker"), any());
        // 确认按顺序调用：校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
        order.verify(stages).advance(1L, "worker", KnowledgeIndexStage.VERIFY, KnowledgeIndexStage.SWITCH_ALIAS, 95);
        // 确认按顺序调用：确保已验证物理索引能从知识读别名访问并返回索引版本。
        order.verify(alias).ensureReadable("test_knowledge_chunk_v1");
        // 确认按顺序调用：验证索引版本有效后，在租约保护下提交索引任务成功终态。
        order.verify(completion).succeed(pending, "worker", 1);
        // 确认发生预期调用，确保本场景只发生预期副作用。
        verify(future).cancel(false);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证解析结果需人工复核时立即结束，不进入向量索引与别名切换。
    void stopsAfterParserRequiresReview() {
        // 模拟 在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        when(parser.process(any(), anyString())).thenReturn(
                // 提供当前测试或业务映射需要的具体数据样本：解析后状态及页数和字符统计。
                new KnowledgeParseWorkerService.ParseWorkerResult("NEEDS_REVIEW", 2, 0));
        // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        executor.execute(claim(KnowledgeIndexStage.PENDING), "worker");
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(embeddings, stages, alias, completion);
        // 确认发生预期调用，确保本场景只发生预期副作用。
        verify(future).cancel(false);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 quotaFailureIsRecordedOnceWithoutAliasOrAutomaticRetry：故障保持明确错误与可恢复状态。
    void quotaFailureIsRecordedOnceWithoutAliasOrAutomaticRetry() {
        // 模拟 在有效领取凭据下处理当前 worker 对应的知识索引阶段；本场景注入依赖失败。
        when(embeddings.process(any(), anyString(), any())).thenThrow(new EmbeddingQuotaExhaustedException());
        // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        executor.execute(claim, "worker");
        // 确认发生预期调用：在当前状态和租约约束下登记处理失败。
        verify(completion).fail(claim, "worker", "MODEL_QUOTA_EXHAUSTED");
        // 确认绝不调用：验证索引版本有效后，在租约保护下提交索引任务成功终态。
        verify(completion, never()).succeed(any(), anyString(), anyInt());
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(alias);
        // 确认只调用一次：在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        verify(embeddings, times(1)).process(any(), anyString(), any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 storageOutageDuringParseUsesBoundedRetryWithoutEmbeddingOrAlias：外部依赖故障不会变成空结果或成功。
    void storageOutageDuringParseUsesBoundedRetryWithoutEmbeddingOrAlias() {
        // 计算并保存 pending（pending）：claim(KnowledgeIndexStage.PENDING)（本 worker 持有的任务领取凭据）。
        var pending = claim(KnowledgeIndexStage.PENDING);
        // 模拟 在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        when(parser.process(any(), anyString())).thenThrow(
                // 提供当前测试或业务映射需要的具体数据样本：统一业务异常。
                new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "private-provider-diagnostic"));
        // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        executor.execute(pending, "worker");
        // 确认发生预期调用：按共享预算安排依赖故障退避重试，预算用尽则进入失败终态。
        verify(completion).retryAfterDependencyFailure(pending, "worker", "KNOWLEDGE_DEPENDENCY_UNAVAILABLE");
        // 确认绝不调用：在当前状态和租约约束下登记处理失败。
        verify(completion, never()).fail(any(), anyString(), anyString());
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(embeddings, alias, stages);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 transientEmbeddingFailureUsesBoundedRetryWithoutPublishing：故障保持明确错误与可恢复状态。
    void transientEmbeddingFailureUsesBoundedRetryWithoutPublishing() {
        // 模拟 在有效领取凭据下处理当前 worker 对应的知识索引阶段；本场景注入依赖失败。
        when(embeddings.process(any(), anyString(), any())).thenThrow(new EmbeddingUnavailableException());
        // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        executor.execute(claim, "worker");
        // 确认发生预期调用：按共享预算安排依赖故障退避重试，预算用尽则进入失败终态。
        verify(completion).retryAfterDependencyFailure(claim, "worker", "EMBEDDING_UNAVAILABLE");
        // 确认绝不调用：在当前状态和租约约束下登记处理失败。
        verify(completion, never()).fail(any(), anyString(), anyString());
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(alias);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证向量化耗时期间独立心跳线程持续续租。
    void backgroundHeartbeatRenewsWhileEmbeddingRuns() {
        // 模拟 在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        when(embeddings.process(any(), anyString(), any())).thenAnswer(call -> {
            // 打开私有对象输入流，调用者负责关闭。
            tick.get().run();
            // 返回verified(KnowledgeIndexStage.VERIFY)。
            return verified(KnowledgeIndexStage.VERIFY);
        }
        );
        // 模拟 确保已验证物理索引能从知识读别名访问并返回索引版本；本场景返回 1。
        when(alias.ensureReadable(anyString())).thenReturn(1);
        // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        executor.execute(claim, "worker");
        // 确认发生预期调用：仅为当前持有且未过期的 worker 租约续期。
        verify(leases, atLeast(5)).heartbeat(1L, "worker");
        // 确认发生预期调用：验证索引版本有效后，在租约保护下提交索引任务成功终态。
        verify(completion).succeed(claim, "worker", 1);
        // 使用 Thread 的 currentThread 处理当前参数，结果用于本段业务约束校验。
        assertFalse(Thread.currentThread().isInterrupted());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 lostLeaseInterruptsWorkAndNeverOverwritesNewOwnersState：租约失效时不得继续写入任务结果。
    void lostLeaseInterruptsWorkAndNeverOverwritesNewOwnersState() {
        // 模拟 在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        when(embeddings.process(any(), anyString(), any())).thenAnswer(call -> {
            // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
            doThrow(new IllegalStateException("lost lease")).when(leases).heartbeat(1L, "worker");
            // 打开私有对象输入流，调用者负责关闭。
            tick.get().run();
            // 使用 Thread 的 currentThread 处理当前参数，结果用于本段业务约束校验。
            assertTrue(Thread.currentThread().isInterrupted());
            // 读取待断言业务调用提供的 getArgument 值，供当前校验或结果映射使用。
            ((Runnable) call.getArgument(2)).run();
            // 返回verified(KnowledgeIndexStage.VERIFY)。
            return verified(KnowledgeIndexStage.VERIFY);
        }
        );
        // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        executor.execute(claim, "worker");
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(alias, completion);
        // 使用 Thread 的 currentThread 处理当前参数，结果用于本段业务约束校验。
        assertFalse(Thread.currentThread().isInterrupted());
        // A cancelled timer task that was already queued must not interrupt subsequent work.
        // 打开私有对象输入流，调用者负责关闭。
        tick.get().run();
        // 使用 Thread 的 currentThread 处理当前参数，结果用于本段业务约束校验。
        assertFalse(Thread.currentThread().isInterrupted());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 timeLimitInterruptsWorkAndRecordsSafeTerminalFailure：故障保持明确错误与可恢复状态。
    void timeLimitInterruptsWorkAndRecordsSafeTerminalFailure() {
        // 模拟 在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        when(embeddings.process(any(), anyString(), any())).thenAnswer(call -> {
            // 使用 当前 UTC 时间 的 set 处理当前参数，结果用于本段业务约束校验。
            now.set(now.get().plus(Duration.ofMinutes(11)));
            // 打开私有对象输入流，调用者负责关闭。
            tick.get().run();
            // 读取待断言业务调用提供的 getArgument 值，供当前校验或结果映射使用。
            ((Runnable) call.getArgument(2)).run();
            // 返回verified(KnowledgeIndexStage.VERIFY)。
            return verified(KnowledgeIndexStage.VERIFY);
        }
        );
        // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        executor.execute(claim, "worker");
        // 确认发生预期调用：在当前状态和租约约束下登记处理失败。
        verify(completion).fail(claim, "worker", "KNOWLEDGE_INDEX_TIMEOUT");
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(alias);
        // 使用 Thread 的 currentThread 处理当前参数，结果用于本段业务约束校验。
        assertFalse(Thread.currentThread().isInterrupted());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证从切换别名阶段恢复时不重复推进已持久化的阶段。
    void resumesAliasStageWithoutRepeatingItsTransition() {
        // 计算并保存 recovered（recovered）：claim(KnowledgeIndexStage.SWITCH_ALIAS)（本 worker 持有的任务领取凭据）。
        var recovered = claim(KnowledgeIndexStage.SWITCH_ALIAS);
        // 模拟 在有效领取凭据下处理当前 worker 对应的知识索引阶段；本场景返回 verified(KnowledgeIndexStage.SWITCH_ALIAS)。
        when(embeddings.process(eq(recovered), anyString(), any())).thenReturn(verified(KnowledgeIndexStage.SWITCH_ALIAS));
        // 模拟 确保已验证物理索引能从知识读别名访问并返回索引版本；本场景返回 1。
        when(alias.ensureReadable(anyString())).thenReturn(1);
        // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
        executor.execute(recovered, "worker");
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(parser, stages);
        // 确认发生预期调用：验证索引版本有效后，在租约保护下提交索引任务成功终态。
        verify(completion).succeed(recovered, "worker", 1);
    }

    // 校验领取条件后取得唯一、有限有效期的处理租约。
    private static KnowledgeIndexJobClaim claim(KnowledgeIndexStage stage) {
        // 返回一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
        return new KnowledgeIndexJobClaim(1, "job", 2, stage, 0, LocalDateTime.of(2026, 10, 19, 5, 1));
    }

    // 构造通过片段核验的索引或发布候选快照。
    private static KnowledgeEmbeddingWorkerService.WorkerResult verified(KnowledgeIndexStage stage) {
        // 返回验证后的物理索引、版本、片段数和恢复阶段结果。
        return new KnowledgeEmbeddingWorkerService.WorkerResult("test_knowledge_chunk_v1", 2, 2, stage);
    }
}
