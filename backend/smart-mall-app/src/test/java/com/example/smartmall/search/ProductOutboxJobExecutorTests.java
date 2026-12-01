// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入Mockito 的参数匹配器，精确控制桩与调用校验。
import static org.mockito.ArgumentMatchers.*;

// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入并发执行器、门闩和原子时序工具。
import java.util.concurrent.*;
// 引入并发执行器、门闩和原子时序工具。
import java.util.concurrent.atomic.*;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;

// 校验独立租约心跳、超时中断和失败记录去重，防止旧持有者继续处理。
class ProductOutboxJobExecutorTests {
    // 把 leases 设为 Mockito 替身，独立控制Outbox 领取、续租与失败退避服务的返回、故障和调用次数。
    ProductOutboxLeaseService leases = mock(ProductOutboxLeaseService.class);
    // 把 worker 设为 Mockito 替身，独立控制Outbox 当前商品投影索引消费服务的返回、故障和调用次数。
    ProductOutboxWorkerService worker = mock(ProductOutboxWorkerService.class);
    // 把 scheduler 设为 Mockito 替身，独立控制独立租约心跳定时执行器的返回、故障和调用次数。
    ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
    // 把 timer 设为 Mockito 替身，独立控制可取消的心跳定时任务句柄的返回、故障和调用次数。
    ScheduledFuture<?> timer = mock(ScheduledFuture.class);
    // 构造 tick：跨回调保存观测值、任务或可推进时间的原子容器，数据由本用例固定。
    AtomicReference<Runnable> tick = new AtomicReference<>();
    // 构造 now：跨回调保存观测值、任务或可推进时间的原子容器，数据由本用例固定。
    AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-10-19T00:00:00Z"));
    // 保存 clock：Clock，来自构造Clock。
    Clock clock = new Clock() {
        // 固定测试时钟为 UTC，确保租约与截止时间断言不受机器时区影响。
        public ZoneId getZone() {
            // 返回 ZoneOffset.UTC，供调用者核对本例的状态或枚举结果。
            return ZoneOffset.UTC; }
        // 测试时钟保持同一受控实例，不在时区转换时引入系统时钟。
        public Clock withZone(ZoneId zone) {
            // 返回 this，供调用者核对本例的状态或枚举结果。
            return this; }
        // 返回测试可手动推进的时间点，确定性触发租约或运行期限边界。
        public Instant instant() {
            // 返回读取响应或构造实时 ES GET 请求得到的测试数据或业务结果。
            return now.get(); }
    };
    // 执行领取独立拥有者令牌的任务并保存claim，后续核对真实返回字段与当前场景预期。
    ProductOutboxClaim claim = ProductOutboxJobSchedulerTests.claim(1);
    // 声明 executor，由用例初始化为Outbox 心跳监控与单任务执行器。
    ProductOutboxJobExecutor executor;

    // 每个用例执行前重新准备合法桩状态，防止相互污染。
    @BeforeEach
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    void setup() {
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(invocation -> {
            // 捕获心跳回调，供用例在远程工作中手动触发租约或超时监控。
            tick.set(invocation.getArgument(0));
            // 返回 timer，供调用者核对本例的状态或枚举结果。
            return timer; })
                .when(scheduler).scheduleWithFixedDelay(any(Runnable.class), anyLong(), anyLong(), any());
        // 初始化 executor 为Outbox 心跳监控与单任务执行器，仅连接本测试的受控依赖。
        executor = new ProductOutboxJobExecutor(leases, worker, scheduler,
                new ProductOutboxWorkerProperties(true, 1, 5000, 0, 20000, Duration.ofSeconds(5)), clock);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 任务处理期间由独立心跳续租，结束后取消定时器且不重复记录失败。
    void independentlyRenewsLeaseDuringWorkAndCancelsHeartbeatAfterCompletion() {
        // 拦截读取当前商品投影并消费索引事件，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(worker.process(eq(claim), eq("owner"), any())).thenAnswer(invocation -> {
            // 手动触发已捕获的独立心跳回调，模拟处理期间续租或运行时限检查。
            tick.get().run();
            // 调用执行器传入的租约/截止时间检查点，使旧持有者或超时任务在业务边界停止。
            ((Runnable) invocation.getArgument(2)).run();
            // 返回构造Result得到的测试数据或业务结果。
            return new ProductOutboxWorkerService.Result(ProductOutboxWorkerService.Status.CONFIRMED, null);
        });
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim, "owner");
        // 确认发生续期并确认当前租约，调用次数为 3。
        verify(leases, times(3)).heartbeat(claim, "owner");
        // 确认没有发生记录固定失败码与重试/终态。
        verify(leases, never()).fail(any(), any(), any());
        // 确认发生取消尚未不可逆执行的任务。
        verify(timer).cancel(false);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 心跳失去租约时中断当前任务，旧持有者不再写失败状态，并清理监控中断。
    void lostLeaseInterruptsWorkAndNeverRecordsOldOwnerFailure() {
        // 构造 count：并发安全的测试计数器，数据由本用例固定。
        var count = new AtomicInteger();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(invocation -> {
            // 仅当 count.incrementAndGet() > 1 成立时执行本测试的条件分支。
            if (count.incrementAndGet() > 1) throw new IllegalStateException("private db error");
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;
        }).when(leases).heartbeat(claim, "owner");
        // 拦截读取当前商品投影并消费索引事件，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(worker.process(eq(claim), eq("owner"), any())).thenAnswer(invocation -> {
            // 手动触发已捕获的独立心跳回调，模拟处理期间续租或运行时限检查。
            tick.get().run();
            // 断言当前线程中断标记（Thread.currentThread().isInterrupted()）：为真。
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            // 调用执行器传入的租约/截止时间检查点，使旧持有者或超时任务在业务边界停止。
            ((Runnable) invocation.getArgument(2)).run();
            // 抛出本用例故意设置的异常；若执行到这里，后续断言将核对它被正确中止或映射。
            throw new AssertionError("Old owner must not continue.");
        });
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim, "owner");
        // 断言当前线程中断标记（Thread.currentThread().isInterrupted()）：为假。
        assertThat(Thread.currentThread().isInterrupted()).isFalse();
        // 确认没有发生记录固定失败码与重试/终态。
        verify(leases, never()).fail(any(), any(), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 单批期限耗尽后停止心跳和任务，只记录固定 WORKER_TIMEOUT 类型。
    void runtimeDeadlineRecordsOnlyTypedTimeoutAfterStoppingHeartbeat() {
        // 拦截读取当前商品投影并消费索引事件，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(worker.process(eq(claim), eq("owner"), any())).thenAnswer(invocation -> {
            // 修改测试状态 now.set(now.get().plusSeconds(6));，准备下一条断言所需的投影或观测条件。
            now.set(now.get().plusSeconds(6));
            // 手动触发已捕获的独立心跳回调，模拟处理期间续租或运行时限检查。
            tick.get().run();
            // 调用执行器传入的租约/截止时间检查点，使旧持有者或超时任务在业务边界停止。
            ((Runnable) invocation.getArgument(2)).run();
            // 抛出本用例故意设置的异常；若执行到这里，后续断言将核对它被正确中止或映射。
            throw new AssertionError("Timed out work must stop.");
        });
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim, "owner");
        // 确认发生记录固定失败码与重试/终态。
        verify(leases).fail(claim, "owner", ProductIndexFailure.WORKER_TIMEOUT);
        // 断言当前线程中断标记（Thread.currentThread().isInterrupted()）：为假。
        assertThat(Thread.currentThread().isInterrupted()).isFalse();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 工作服务已记录模型故障时，外层执行器不得再次记录失败。
    void recordedProviderFailureIsNotWrittenTwice() {
        // 预设读取当前商品投影并消费索引事件返回 new ProductOutboxWorkerService.Result( ProductOutboxWorkerService.Status.FAILURE_RECORDED, ProductIndexFailure.MODEL_QUOTA_EXHAUSTED)，使本例进入指定业务状态。
        when(worker.process(eq(claim), eq("owner"), any())).thenReturn(new ProductOutboxWorkerService.Result(
                ProductOutboxWorkerService.Status.FAILURE_RECORDED, ProductIndexFailure.MODEL_QUOTA_EXHAUSTED));
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim, "owner");
        // 确认没有发生记录固定失败码与重试/终态。
        verify(leases, never()).fail(any(), any(), any());
    }
}
