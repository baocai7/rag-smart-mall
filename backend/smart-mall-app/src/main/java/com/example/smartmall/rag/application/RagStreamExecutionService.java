// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Duration;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Objects;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.CancellationException;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.CopyOnWriteArrayList;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.ExecutorService;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.Future;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.ScheduledExecutorService;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.ScheduledFuture;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.TimeUnit;
// 引入原子变量，协调流任务、取消和清理之间的跨线程竞争。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入原子变量，协调流任务、取消和清理之间的跨线程竞争。
import java.util.concurrent.atomic.AtomicReference;
// 使用回调传递流事件，不绑定具体传输实现。
import java.util.function.Consumer;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import org.springframework.beans.factory.annotation.Qualifier;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;

/** Bounded provider-neutral stream execution with deadline and cooperative cancellation. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 以有界线程池执行流任务，提供截止取消、协作式中断和一次性取消回调。
public class RagStreamExecutionService {

    // 保存流生成工作线程池。
    private final ExecutorService executor;
    // 保存超时与心跳调度器。
    private final ScheduledExecutorService scheduler;
    // 保存任务截止时长或截止任务引用。
    private final Duration timeout;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagStreamExecutionService(@Qualifier("ragStreamExecutor") ExecutorService executor,
            @Qualifier("ragStreamScheduler") ScheduledExecutorService scheduler,
            RagStreamExecutionProperties properties) {
        // 装配流生成工作线程池。
        this.executor = executor;
        // 装配超时与心跳调度器。
        this.scheduler = scheduler;
        // 装配任务截止时长或截止任务引用。
        this.timeout = properties.timeout();
    }

    // 排队执行受取消令牌约束的流工作，并返回可取消、可等待的句柄。
    public StreamHandle start(StreamWork work, Consumer<RagSseEvent> sink) {
        // 要求必需输入或依赖存在，避免在业务途中出现空指针。
        Objects.requireNonNull(work, "work");
        // 要求必需输入或依赖存在，避免在业务途中出现空指针。
        Objects.requireNonNull(sink, "sink");
        // 为当前流任务创建协作式取消令牌，工作线程与关闭回调共享该取消状态。
        CancellationToken token = new CancellationToken();
        // 初始化后台任务 Future 的原子引用，由参与工作与清理的线程原子更新。
        AtomicReference<Future<?>> futureRef = new AtomicReference<>();
        // 初始化截止调度 Future 的原子引用，由参与工作与清理的线程原子更新。
        AtomicReference<ScheduledFuture<?>> timeoutRef = new AtomicReference<>();
        // 构造当前后台任务的取消与等待句柄，固定当前处理阶段所需的字段。
        StreamHandle handle = new StreamHandle(token, futureRef, timeoutRef);
        // 把受取消令牌保护的流任务提交到有界线程池，返回可中断的 Future。
        Future<?> future = executor.submit(() -> {
            try {
                // 把取消令牌和受保护事件出口传给实际后台工作。
                work.run(token, event -> {
                    // 检查调用是否已被取消，避免取消后继续检索、生成或推送。
                    token.throwIfCancelled();
                    // 向调用方提供的事件出口传递本次协议事件。
                    sink.accept(event);
                });
            // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
            } catch (InterruptedException exception) {
                // 恢复线程中断状态，交由上层取消与线程池处理。
                Thread.currentThread().interrupt();
                // 触发协作式取消并尝试中断后台工作。
                handle.cancel();
            // 捕获取消信号后统一取消句柄，通知监听器清理；此工作包装器不再重抛该异常。
            } catch (CancellationException exception) {
                // 触发协作式取消并尝试中断后台工作。
                handle.cancel();
            // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
            } catch (Exception exception) {
                // 只记录首个非取消后台异常，避免后续错误覆盖原始原因。
                token.fail(exception);
            // 无论工作成功、失败或取消，都执行此处登记的资源清理。
            } finally {
                // 读取可能尚未登记的截止任务引用；工作完成后若非空则撤销它。
                ScheduledFuture<?> timeoutTask = timeoutRef.get();
                // 只有成功登记了后台或调度任务时才尝试取消它。
                if (timeoutTask != null) {
                    // 工作结束时撤销尚未执行的超时取消任务。
                    timeoutTask.cancel(false);
                }
            }
        });
        // 登记后台任务引用，使并发取消能找到已提交的工作。
        futureRef.set(future);
        try {
            // 登记截止取消任务，避免后台流无限占用资源。
            ScheduledFuture<?> deadline = scheduler.schedule(handle::cancel, timeout.toMillis(), TimeUnit.MILLISECONDS);
            // 登记截止调度引用，使工作提前结束时可以撤销超时取消。
            timeoutRef.set(deadline);
            // 工作已经结束时立即撤销刚建立的截止任务，避免多余取消。
            if (future.isDone()) deadline.cancel(false);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (RuntimeException exception) {
            // 触发协作式取消并尝试中断后台工作。
            handle.cancel();
            // 保留原始业务或取消异常，交给上层统一响应与资源清理。
            throw exception;
        }
        // 返回当前后台任务的取消与等待句柄。
        return handle;
    }

    // 约束为单一抽象方法，允许通过 lambda 注入实现。
    @FunctionalInterface
    // 定义接受取消令牌和事件出口的后台工作契约。
    public interface StreamWork {
        // 执行已准入的生成工作，并按检索、生成、引用、完成的协议顺序发送事件。
        void run(CancellationToken token, Consumer<RagSseEvent> sink) throws Exception;
    }

    // 共享取消及首次失败状态，供后台工作在关键点主动检查。
    public static final class CancellationToken {
        // 保存跨线程共享的取消标记。
        private final AtomicBoolean cancelled = new AtomicBoolean();
        // 保存首次后台异常的原子记录。
        private final AtomicReference<Throwable> failure = new AtomicReference<>();

        // 读取任务取消标记，供协作式取消和清理使用。
        public boolean isCancelled() {
            // 返回跨线程共享的取消状态。
            return cancelled.get();
        }

        // 发现取消标记或线程中断时抛出取消异常，阻止继续调用和发事件。
        public void throwIfCancelled() {
            // 同时接受主动取消和线程中断，两者任一成立便停止工作。
            if (isCancelled() || Thread.currentThread().isInterrupted()) {
                // 以取消异常终止旧工作，避免继续提交不再有效的结果。
                throw new CancellationException("RAG stream was cancelled.");
            }
        }

        // 设置令牌取消标记，由工作在后续关键点主动抛出取消异常。
        private void cancel() {
            // 设置取消标记，后续关键点检查会终止工作。
            cancelled.set(true);
        }

        // 只保留首个后台异常，供任务失败状态记录使用。
        private void fail(Throwable throwable) {
            // 以原子比较更新协调版本或一次性标记，避免竞争覆盖。
            failure.compareAndSet(null, throwable);
        }
    }

    // 提供任务取消、取消监听与有界等待，协调工作和截止任务。
    public static final class StreamHandle {
        // 保存协作式取消令牌或游客归属随机令牌。
        private final CancellationToken token;
        // 保存可中断的后台工作 Future。
        private final AtomicReference<Future<?>> future;
        // 保存任务截止时长或截止任务引用。
        private final AtomicReference<ScheduledFuture<?>> timeout;
        // 保存允许并发注册的一次性取消监听器。
        private final CopyOnWriteArrayList<Runnable> cancellationListeners = new CopyOnWriteArrayList<>();

        // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
        private StreamHandle(CancellationToken token, AtomicReference<Future<?>> future,
                AtomicReference<ScheduledFuture<?>> timeout) {
            // 装配协作式取消令牌或游客归属随机令牌。
            this.token = token;
            // 装配可中断的后台工作 Future。
            this.future = future;
            // 装配任务截止时长或截止任务引用。
            this.timeout = timeout;
        }

        // 先标记取消，再撤销截止任务并中断后台工作，最后通知一次性清理监听器。
        public boolean cancel() {
            // 首先设置协作式取消标记，使尚未中断的代码也能主动退出。
            token.cancel();
            // 读取截止任务引用；取消时若已登记，则撤销后续超时回调。
            ScheduledFuture<?> timeoutTask = timeout.get();
            // 只有成功登记了后台或调度任务时才尝试取消它。
            if (timeoutTask != null) {
                // 工作结束时撤销尚未执行的超时取消任务。
                timeoutTask.cancel(false);
            }
            // 读取当前已登记的工作 Future，可能尚为空，后续按存在性取消或等待。
            Future<?> task = future.get();
            // 没有任务时视为已取消；否则保存 Future.cancel(true) 是否成功接纳取消请求。
            boolean cancelled = task == null || task.cancel(true);
            // 逐个执行已注册取消清理回调，每个回调自身保证最多执行一次。
            for (Runnable listener : cancellationListeners) listener.run();
            // 返回底层任务取消请求是否成功接纳；协作式取消标记此前已经设置。
            return cancelled;
        }

        /** Each listener runs once, including registration racing with or following cancellation. */
        // 注册最多执行一次的清理回调，并处理注册与取消同时发生的竞争。
        public void onCancellation(Runnable action) {
            // 要求必需输入或依赖存在，避免在业务途中出现空指针。
            Objects.requireNonNull(action, "action");
            // 初始化保证本回调只执行一次的原子标记，由参与工作与清理的线程原子更新。
            AtomicBoolean invoked = new AtomicBoolean();
            // 读取仅执行一次且保留线程中断状态的清理包装器，作为本轮后续校验和返回的依据。
            Runnable once = () -> {
                // 以原子比较更新协调版本或一次性标记，避免竞争覆盖。
                if (invoked.compareAndSet(false, true)) {
                    // 暂时读取并清除中断状态，允许资源清理回调正常执行。
                    boolean interrupted = Thread.interrupted();
                    try { action.run(); }
                    // 容忍其他线程已抢先完成终态或清理，避免覆盖原始结果。
                    catch (RuntimeException ignored) {
                        // One cleanup failure must not prevent interrupting work or other cleanup.
                    // 无论工作成功、失败或取消，都执行此处登记的资源清理。
                    } finally {
                        // 恢复线程中断状态，交由上层取消与线程池处理。
                        if (interrupted) Thread.currentThread().interrupt();
                    }
                }
            };
            // 登记经过一次性包装的取消回调，支持并发注册。
            cancellationListeners.add(once);
            // 取消可能先于回调注册发生，因此注册后立即补做一次检查。
            if (isCancelled()) once.run();
        }

        // 读取任务取消标记，供协作式取消和清理使用。
        public boolean isCancelled() {
            // 返回当前共享令牌的取消状态。
            return token.isCancelled();
        }

        // 在给定时间内等待工作结束，超时返回假，已完成或取消返回真。
        public boolean await(Duration duration) throws InterruptedException {
            // 读取当前已登记的工作 Future，可能尚为空，后续按存在性取消或等待。
            Future<?> task = future.get();
            // 任务尚未登记时无法等待，直接返回未完成。
            if (task == null) {
                // 后台任务尚未登记，当前无法确认其完成，因此返回 false。
                return false;
            }
            try {
                // 只在调用方给定期限内等待任务，防止无限阻塞。
                task.get(duration.toNanos(), TimeUnit.NANOSECONDS);
                // Future 已在给定时间内正常完成，返回等待成功。
                return true;
            // 指定等待时长内任务未结束，返回 false，让调用方决定是否继续等待。
            } catch (java.util.concurrent.TimeoutException exception) {
                // 等待超时但不据此取消任务，返回 false 供调用方决定下一步。
                return false;
            // 任务已异常结束或已被取消，都代表等待结束；此处捕获后返回 true，不向上传播取消异常。
            } catch (java.util.concurrent.ExecutionException | CancellationException exception) {
                // 异常完成和取消都意味着后台工作已结束，因此等待结果为 true。
                return true;
            }
        }
    }
}
