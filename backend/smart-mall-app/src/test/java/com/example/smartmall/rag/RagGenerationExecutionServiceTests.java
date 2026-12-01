// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThrows 断言能力，用于比较业务结果与预期。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 Mockito 的 doThrow，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.doThrow;
// 引入 Mockito 的 mock，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.when;
// 引入 Mockito 的 any，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.any;

// 引入被测 RAG 协作者或数据模型 RagGenerationExecutionService。
import com.example.smartmall.rag.application.RagGenerationExecutionService;
// 引入被测 RAG 协作者或数据模型 RagStreamExecutionProperties。
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
// 引入被测 RAG 协作者或数据模型 RagStreamExecutionService。
import com.example.smartmall.rag.application.RagStreamExecutionService;
// 引入被测 RAG 协作者或数据模型 ConversationOwner。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入被测 RAG 协作者或数据模型 RagConcurrencyAdmission。
import com.example.smartmall.rag.domain.RagConcurrencyAdmission;
// 引入时间类型 Duration，固定测试时钟或计算超时边界。
import java.time.Duration;
// 引入并发工具 CountDownLatch，控制异步任务顺序并观察取消结果。
import java.util.concurrent.CountDownLatch;
// 引入并发工具 ExecutorService，控制异步任务顺序并观察取消结果。
import java.util.concurrent.ExecutorService;
// 引入并发工具 Executors，控制异步任务顺序并观察取消结果。
import java.util.concurrent.Executors;
// 引入并发工具 ScheduledExecutorService，控制异步任务顺序并观察取消结果。
import java.util.concurrent.ScheduledExecutorService;
// 引入并发工具 TimeUnit，控制异步任务顺序并观察取消结果。
import java.util.concurrent.TimeUnit;
// 引入并发工具 RejectedExecutionException，控制异步任务顺序并观察取消结果。
import java.util.concurrent.RejectedExecutionException;
// 引入 JUnit 的 AfterEach，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.AfterEach;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 生成任务在正常、失败、拒绝和取消路径上的许可释放测试。
class RagGenerationExecutionServiceTests {

    // 创建测试专用线程池 executor，控制任务并发或截止时间调度。
    private final ExecutorService executor = Executors.newFixedThreadPool(1);
    // 创建测试专用线程池 scheduler，控制任务并发或截止时间调度。
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    // 创建流任务执行器，提供截止时间、取消标记与回调清理，注入当前测试的模拟协作者。
    private final RagStreamExecutionService streams = new RagStreamExecutionService(executor, scheduler,
            new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1));
    // 模拟所有者与模型两层并发准入端口，隔离外部调用。
    private final RagConcurrencyAdmission admission = mock(RagConcurrencyAdmission.class);
    // 模拟依赖 permit 的返回与失败，隔离外部调用。
    private final RagConcurrencyAdmission.Permit permit = mock(RagConcurrencyAdmission.Permit.class);
    // 创建生成执行器，把并发许可与后台任务生命周期关联，注入当前测试的模拟协作者。
    private final RagGenerationExecutionService service = new RagGenerationExecutionService(admission, streams);
    // 准备本次测试会话的归属身份。
    private final ConversationOwner owner = new ConversationOwner(42L, null);

    @AfterEach
    // 结束本测试创建的执行器与调度器，避免测试线程遗留。
    void close() {
        // 立即结束测试线程池并中断尚未完成的任务。
        executor.shutdownNow();
        // 立即结束测试线程池并中断尚未完成的任务。
        scheduler.shutdownNow();
    }

    @Test
    // 验证生成任务正常结束后释放并发许可。
    void releasesPermitWhenWorkerCompletes() throws Exception {
        // 设置申请所有者与模型维度的并发许可时返回 permit。
        when(admission.acquire(owner)).thenReturn(permit);
        // 准备后台任务已完成的同步信号。
        CountDownLatch finished = new CountDownLatch(1);

        // 准备可以取消并观察后台工作状态的任务句柄。
        var handle = service.start(owner, (token, sink) -> finished.countDown(), event -> { });

        // 检查后台任务已完成的同步信号是否在时限内达成应为真。
        assertThat(finished.await(1, TimeUnit.SECONDS)).isTrue();
        // 检查可以取消并观察后台工作状态的任务句柄是否在时限内达成应为真。
        assertThat(handle.await(Duration.ofSeconds(1))).isTrue();
        // 核对确实关闭流资源或释放并发许可，使用断言中给定的所有者、状态和业务参数。
        verify(permit).close();
    }

    @Test
    // 验证生成任务抛出异常后仍释放并发许可。
    void releasesPermitWhenWorkerFails() throws Exception {
        // 设置申请所有者与模型维度的并发许可时返回 permit。
        when(admission.acquire(owner)).thenReturn(permit);
        // 准备后台任务已完成的同步信号。
        CountDownLatch finished = new CountDownLatch(1);

        // 准备可以取消并观察后台工作状态的任务句柄。
        var handle = service.start(owner, (token, sink) -> {
            // 发出“后台任务已完成的同步信号”信号。
            finished.countDown();
            // 抛出当前场景指定的合成故障，验证上层的错误或清理契约。
            throw new IllegalStateException("provider failure");
        }, event -> { });

        // 检查后台任务已完成的同步信号是否在时限内达成应为真。
        assertThat(finished.await(1, TimeUnit.SECONDS)).isTrue();
        // 检查可以取消并观察后台工作状态的任务句柄是否在时限内达成应为真。
        assertThat(handle.await(Duration.ofSeconds(1))).isTrue();
        // 核对确实关闭流资源或释放并发许可，使用断言中给定的所有者、状态和业务参数。
        verify(permit).close();
    }

    @Test
    // 验证执行队列拒绝任务时立即释放已经取得的并发许可。
    void releasesPermitWhenQueueRejects() {
        // 设置申请所有者与模型维度的并发许可时返回 permit。
        when(admission.acquire(owner)).thenReturn(permit);
        // 模拟流任务执行器，提供截止时间、取消标记与回调清理，隔离外部调用。
        RagStreamExecutionService rejectingStreams = mock(RagStreamExecutionService.class);
        // 使向执行器提交带截止时间和取消标记的工作抛出本场景指定异常，观察错误传播与后续调用边界。
        when(rejectingStreams.start(any(), any())).thenThrow(new RejectedExecutionException("queue full"));
        // 创建生成执行器，把并发许可与后台任务生命周期关联，注入当前测试的模拟协作者。
        RagGenerationExecutionService rejectingService = new RagGenerationExecutionService(
                admission, rejectingStreams);

        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThrows(RejectedExecutionException.class,
                // 取得并发许可后启动可取消的生成任务。
                () -> rejectingService.start(owner, (token, sink) -> { }, event -> { }));
        // 核对确实关闭流资源或释放并发许可，使用断言中给定的所有者、状态和业务参数。
        verify(permit).close();
    }

    @Test
    // 验证排队任务取消后许可仅释放一次，队列恢复也不会调用供应商。
    void cancellationWhileQueuedReleasesPermitWithoutRunningProvider() throws Exception {
        // 准备执行器唯一工作线程已被占位的同步信号。
        var occupied = new CountDownLatch(1);
        // 准备由测试线程放行占位任务的同步屏障。
        var release = new CountDownLatch(1);
        // 向测试执行器提交占位任务或同步屏障；通知并发测试已达到指定执行阶段。
        executor.submit(() -> { occupied.countDown(); release.await(); return null; });
        // 检查执行器唯一工作线程已被占位的同步信号是否在时限内达成应为真。
        assertThat(occupied.await(1, TimeUnit.SECONDS)).isTrue();
        // 设置申请所有者与模型维度的并发许可时返回 permit。
        when(admission.acquire(owner)).thenReturn(permit);
        // 准备供应商工作是否真正运行的原子标志。
        var ran = new java.util.concurrent.atomic.AtomicBoolean();
        // 把可能触发取消或任务拒绝的步骤放入保护区，最终必须放行占位线程或观察中断。
        try {
            // 准备可以取消并观察后台工作状态的任务句柄。
            var handle = service.start(owner, (token, sink) -> ran.set(true), event -> { });
            // 取消后台任务并触发关联清理。
            handle.cancel();
            // 取消后台任务并触发关联清理。
            handle.cancel();
            // 核对确实关闭流资源或释放并发许可，使用断言中给定的所有者、状态和业务参数。
            verify(permit).close();
            // 发出“由测试线程放行占位任务的同步屏障”信号。
            release.countDown();
            // 向测试执行器提交占位任务或同步屏障。
            executor.submit(() -> { }).get(1, TimeUnit.SECONDS);
            // 检查供应商工作是否真正运行的原子标志的读取值应为假。
            assertThat(ran.get()).isFalse();
            // 核对确实关闭流资源或释放并发许可，使用断言中给定的所有者、状态和业务参数。
            verify(permit).close();
        // 无论断言是否成功都释放并发屏障，避免占位线程阻塞后续测试。
        } finally { release.countDown(); }
    }
}
