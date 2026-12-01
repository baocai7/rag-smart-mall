// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;

// 引入被测 RAG 协作者或数据模型 RagStreamExecutionProperties。
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
// 引入被测 RAG 协作者或数据模型 RagStreamExecutionService。
import com.example.smartmall.rag.application.RagStreamExecutionService;
// 引入时间类型 Duration，固定测试时钟或计算超时边界。
import java.time.Duration;
// 引入并发工具 ExecutorService，控制异步任务顺序并观察取消结果。
import java.util.concurrent.ExecutorService;
// 引入并发工具 Executors，控制异步任务顺序并观察取消结果。
import java.util.concurrent.Executors;
// 引入并发工具 ScheduledExecutorService，控制异步任务顺序并观察取消结果。
import java.util.concurrent.ScheduledExecutorService;
// 引入并发工具 CountDownLatch，控制异步任务顺序并观察取消结果。
import java.util.concurrent.CountDownLatch;
// 引入并发工具 TimeUnit，控制异步任务顺序并观察取消结果。
import java.util.concurrent.TimeUnit;
// 引入 JUnit 的 AfterEach，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.AfterEach;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 后台流任务的截止时间、线程中断与取消清理测试。
class RagStreamExecutionServiceTests {

    // 创建测试专用线程池 executor，控制任务并发或截止时间调度。
    private final ExecutorService executor = Executors.newFixedThreadPool(1);
    // 创建测试专用线程池 scheduler，控制任务并发或截止时间调度。
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    // 创建流任务执行器，提供截止时间、取消标记与回调清理，注入当前测试的模拟协作者。
    private final RagStreamExecutionService service = new RagStreamExecutionService(executor, scheduler,
            new RagStreamExecutionProperties(Duration.ofMillis(100), 1, 1));

    @AfterEach
    // 结束本测试创建的执行器与调度器，避免测试线程遗留。
    void close() {
        // 立即结束测试线程池并中断尚未完成的任务。
        executor.shutdownNow();
        // 立即结束测试线程池并中断尚未完成的任务。
        scheduler.shutdownNow();
    }

    @Test
    // 验证客户端取消会中断正在等待的供应商工作，并记录取消状态。
    void clientCancellationInterruptsProviderWork() throws Exception {
        // 准备工作线程已经开始执行的同步信号。
        CountDownLatch started = new CountDownLatch(1);
        // 准备阻塞任务已经被中断并停止的同步信号。
        CountDownLatch stopped = new CountDownLatch(1);
        // 准备可以取消并观察后台工作状态的任务句柄。
        var handle = service.start((token, sink) -> {
            // 发出“工作线程已经开始执行的同步信号”信号。
            started.countDown();
            // 把可能触发取消或任务拒绝的步骤放入保护区，最终必须放行占位线程或观察中断。
            try {
                // 持续模拟供应商工作，直到取消检查抛错或等待被中断。
                while (true) {
                    // 检查取消标记并及时停止后续生成工作。
                    token.throwIfCancelled();
                    // 让合成供应商任务保持阻塞以触发取消或超时。
                    Thread.sleep(1_000);
                }
            // 捕获取消或截止时间导致的中断，记录任务停止并继续传播中断。
            } catch (InterruptedException exception) {
                // 发出“阻塞任务已经被中断并停止的同步信号”信号。
                stopped.countDown();
                // 把已捕获的中断继续交给任务执行器，保留取消路径的终止语义。
                throw exception;
            }
        }, event -> { });

        // 检查工作线程已经开始执行的同步信号是否在时限内达成应为真。
        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
        // 检查本次取消是否成功生效应为真。
        assertThat(handle.cancel()).isTrue();
        // 检查阻塞任务已经被中断并停止的同步信号是否在时限内达成应为真。
        assertThat(stopped.await(1, TimeUnit.SECONDS)).isTrue();
        // 检查任务是否已取消应为真。
        assertThat(handle.isCancelled()).isTrue();
    }

    @Test
    // 验证达到执行截止时间后中断停滞工作，而不是无限等待模型。
    void deadlineCancelsAStalledProviderWork() throws Exception {
        // 准备阻塞任务已经被中断并停止的同步信号。
        CountDownLatch stopped = new CountDownLatch(1);
        // 准备可以取消并观察后台工作状态的任务句柄。
        var handle = service.start((token, sink) -> {
            // 把可能触发取消或任务拒绝的步骤放入保护区，最终必须放行占位线程或观察中断。
            try {
                // 让合成供应商任务保持阻塞以触发取消或超时。
                Thread.sleep(1_000);
            // 捕获取消或截止时间导致的中断，记录任务停止并继续传播中断。
            } catch (InterruptedException exception) {
                // 发出“阻塞任务已经被中断并停止的同步信号”信号。
                stopped.countDown();
                // 把已捕获的中断继续交给任务执行器，保留取消路径的终止语义。
                throw exception;
            }
        }, event -> { });

        // 检查阻塞任务已经被中断并停止的同步信号是否在时限内达成应为真。
        assertThat(stopped.await(2, TimeUnit.SECONDS)).isTrue();
        // 检查任务是否已取消应为真。
        assertThat(handle.isCancelled()).isTrue();
    }

    @Test
    // 验证取消回调无论提前或延迟注册都只运行一次，单个回调失败不妨碍其他回调。
    void cancellationListenersRunOnceEvenWhenRegisteredAfterCancel() {
        // 准备第一次结果或首次注册的取消回调计数。
        var first = new java.util.concurrent.atomic.AtomicInteger();
        // 准备在取消完成后才注册的清理回调执行次数。
        var late = new java.util.concurrent.atomic.AtomicInteger();
        // 准备可以取消并观察后台工作状态的任务句柄。
        var handle = service.start((token, sink) -> Thread.sleep(1_000), event -> { });
        // 注册取消清理回调，取消后补注册也应执行一次。
        handle.onCancellation(first::incrementAndGet);
        // 注册取消清理回调，取消后补注册也应执行一次。
        handle.onCancellation(() -> { throw new IllegalStateException("synthetic cleanup failure"); });
        // 取消后台任务并触发关联清理。
        handle.cancel();
        // 注册取消清理回调，取消后补注册也应执行一次。
        handle.onCancellation(late::incrementAndGet);
        // 取消后台任务并触发关联清理。
        handle.cancel();
        // 检查第一次结果或首次注册的取消回调计数的读取值应等于 1。
        assertThat(first.get()).isEqualTo(1);
        // 检查在取消完成后才注册的清理回调执行次数的读取值应等于 1。
        assertThat(late.get()).isEqualTo(1);
    }

    @Test
    // 验证截止调度器拒绝注册时，已经排队的模型工作也会被取消。
    void rejectedDeadlineSchedulerCancelsQueuedWork() throws Exception {
        // 准备执行器唯一工作线程已被占位的同步信号。
        var occupied = new CountDownLatch(1);
        // 准备由测试线程放行占位任务的同步屏障。
        var release = new CountDownLatch(1);
        // 向测试执行器提交占位任务或同步屏障；通知并发测试已达到指定执行阶段。
        executor.submit(() -> { occupied.countDown(); release.await(); return null; });
        // 检查执行器唯一工作线程已被占位的同步信号是否在时限内达成应为真。
        assertThat(occupied.await(1, TimeUnit.SECONDS)).isTrue();
        // 准备供应商工作是否真正运行的原子标志。
        var ran = new java.util.concurrent.atomic.AtomicBoolean();
        // 关闭测试调度器，使后续截止时间注册被拒绝。
        scheduler.shutdown();
        // 把可能触发取消或任务拒绝的步骤放入保护区，最终必须放行占位线程或观察中断。
        try {
            // 验证向执行器提交带截止时间和取消标记的工作必须抛出异常；后续链式断言核对类型和业务错误码。
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.start(
                    // 更新本测试共享状态，用于驱动或观察回调执行后的结果。
                    (token, sink) -> ran.set(true), event -> { }))
                    // 要求前述实际结果异常类型为 java.util.concurrent.RejectedExecutionException.class。
                    .isInstanceOf(java.util.concurrent.RejectedExecutionException.class);
            // 发出“由测试线程放行占位任务的同步屏障”信号。
            release.countDown();
            // 向测试执行器提交占位任务或同步屏障。
            executor.submit(() -> { }).get(1, TimeUnit.SECONDS);
            // 检查供应商工作是否真正运行的原子标志的读取值应为假。
            assertThat(ran.get()).isFalse();
        // 无论断言是否成功都释放并发屏障，避免占位线程阻塞后续测试。
        } finally { release.countDown(); }
    }

    @Test
    // 验证任务自身抛取消异常时清理回调全部执行，清理过程不继承中断标志。
    void cancellationRaisedInsideWorkRunsAllCleanupListenersWithoutInterrupt() throws Exception {
        // 准备工作线程已经开始执行的同步信号。
        var started = new CountDownLatch(1);
        // 准备由测试线程放行占位任务的同步屏障。
        var release = new CountDownLatch(1);
        // 准备取消清理回调已执行的同步信号。
        var cleaned = new CountDownLatch(1);
        // 准备清理回调看到的线程中断标志。
        var cleanupInterrupted = new java.util.concurrent.atomic.AtomicBoolean(true);
        // 准备第二个清理回调被执行的次数。
        var secondCleanup = new java.util.concurrent.atomic.AtomicInteger();
        // 准备可以取消并观察后台工作状态的任务句柄。
        var handle = service.start((token, sink) -> {
            // 发出“工作线程已经开始执行的同步信号”信号。
            started.countDown();
            // 等待“由测试线程放行占位任务的同步屏障”，让测试在指定位置注入取消或状态变化。
            release.await();
            // 在任务退出前设置中断标志，验证取消清理会暂时清除该标志再运行全部回调。
            Thread.currentThread().interrupt();
            // 主动模拟取消，让被测流程证明不会继续生成或返回旧结果。
            throw new java.util.concurrent.CancellationException("Synthetic owner revocation");
        }, event -> { });
        // 检查工作线程已经开始执行的同步信号是否在时限内达成应为真。
        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
        // 注册取消清理回调，取消后补注册也应执行一次。
        handle.onCancellation(() -> {
            // 记录清理回调实际看到的中断状态，验证执行器运行清理前清除了中断。
            cleanupInterrupted.set(Thread.currentThread().isInterrupted());
            // 发出“取消清理回调已执行的同步信号”信号。
            cleaned.countDown();
        });
        // 注册取消清理回调，取消后补注册也应执行一次。
        handle.onCancellation(() -> {
            // 检查清理回调所在线程的中断标志应为假。
            assertThat(Thread.currentThread().isInterrupted()).isFalse();
            // 累计实际执行次数，验证取消检查或清理回调按预期触发且不重复。
            secondCleanup.incrementAndGet();
        });
        // 发出“由测试线程放行占位任务的同步屏障”信号。
        release.countDown();
        // 检查取消清理回调已执行的同步信号是否在时限内达成应为真。
        assertThat(cleaned.await(1, TimeUnit.SECONDS)).isTrue();
        // 检查清理回调看到的线程中断标志的读取值应为假。
        assertThat(cleanupInterrupted.get()).isFalse();
        // 检查任务是否已取消应为真。
        assertThat(handle.isCancelled()).isTrue();
        // 向测试执行器提交占位任务或同步屏障。
        executor.submit(() -> { }).get(1, TimeUnit.SECONDS);
        // 检查第二个清理回调被执行的次数的读取值应等于 1。
        assertThat(secondCleanup.get()).isEqualTo(1);
    }
}
