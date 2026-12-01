// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagSseStream;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ErrorCode;
// 识别底层 SSE 写入失败。
import java.io.IOException;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Duration;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Objects;
// 引入原子变量，协调流任务、取消和清理之间的跨线程竞争。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import org.springframework.http.MediaType;
// 使用 Spring MVC 的 SSE 发射器维持流式 HTTP 响应。
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Ordered Spring MVC SSE transport for validated RAG events.
 *
 * <p>The bridge deliberately owns no retrieval, model, or persistence workflow. The caller
 * must produce events in the provider-neutral contract; this class validates the state machine,
 * serializes sends, and turns disconnect/transport failures into a terminal transport state.</p>
 */
// 串行发送已校验的 SSE 事件，维护传输终态并在发送前保存短期回放事件。
public final class RagSseEmitterBridge {

    // 无显式配置时 SSE 传输使用十五秒超时。
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(15);

    // 保存Spring MVC SSE 发送器。
    private final SseEmitter emitter;
    // 保存短期 SSE 回放存储。
    private final RagSseReplayStore replayStore;
    // 保存已按协议验证的内存事件序列。
    private final RagSseStream stream = new RagSseStream();
    // 保存线程安全的连接关闭标记。
    private final AtomicBoolean closed = new AtomicBoolean();
    // 保存底层传输完成操作的幂等标记。
    private final AtomicBoolean transportCompleted = new AtomicBoolean();

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    private RagSseEmitterBridge(SseEmitter emitter, RagSseReplayStore replayStore) {
        // 装配Spring MVC SSE 发送器。
        this.emitter = Objects.requireNonNull(emitter, "emitter");
        // 装配短期 SSE 回放存储。
        this.replayStore = Objects.requireNonNull(replayStore, "replayStore");
        // 底层响应完成时同步设置关闭与已完成标记，防止重复完成。
        emitter.onCompletion(() -> { closed.set(true); transportCompleted.set(true); });
        // 底层响应超时时标记连接已关闭。
        emitter.onTimeout(() -> closed.set(true));
        // 底层传输异常也触发关闭标记或统一断连清理。
        emitter.onError(error -> closed.set(true));
    }

    // 创建或接入当前 SSE 流；请求入口先保存消息并领取生成权。
    public static RagSseEmitterBridge open() {
        // 按给定或默认超时建立传输，未提供存储时使用空回放实现。
        return open(DEFAULT_TIMEOUT);
    }

    // 创建或接入当前 SSE 流；请求入口先保存消息并领取生成权。
    public static RagSseEmitterBridge open(Duration timeout) {
        // 按给定或默认超时建立传输，未提供存储时使用空回放实现。
        return open(timeout, RagSseReplayStore.noop());
    }

    // 创建或接入当前 SSE 流；请求入口先保存消息并领取生成权。
    public static RagSseEmitterBridge open(Duration timeout, RagSseReplayStore replayStore) {
        // 传输超时必须为正且不超过五分钟，否则拒绝创建连接。
        if (timeout == null || timeout.isZero() || timeout.isNegative()
                || timeout.compareTo(Duration.ofMinutes(5)) > 0) {
            // SSE 连接超时必须在一毫秒至五分钟之间，防止无限占用连接。
            throw new IllegalArgumentException("SSE timeout must be between 1ms and 5 minutes.");
        }
        // 创建有界超时 SSE 桥接器，绑定调用方提供的回放边界。
        return new RagSseEmitterBridge(new SseEmitter(timeout.toMillis()), replayStore);
    }

    /** Wrap an emitter created by a controller when the endpoint owns timeout configuration. */
    // 包装调用方已经创建并配置超时的 Spring SSE 发射器。
    public static RagSseEmitterBridge fromEmitter(SseEmitter emitter) {
        // 包装已有发射器，并使用不保存事件的空回放实现。
        return fromEmitter(emitter, RagSseReplayStore.noop());
    }

    // 包装调用方已经创建并配置超时的 Spring SSE 发射器。
    public static RagSseEmitterBridge fromEmitter(SseEmitter emitter, RagSseReplayStore replayStore) {
        // 创建有界超时 SSE 桥接器，绑定调用方提供的回放边界。
        return new RagSseEmitterBridge(emitter, replayStore);
    }

    // 暴露底层 Spring SSE 发射器以接入 HTTP 响应与生命周期回调。
    public SseEmitter emitter() {
        // 返回Spring MVC SSE 发送器。
        return emitter;
    }

    // 校验事件顺序，必要时先保存回放，再发送 SSE；终态事件会关闭传输。
    public synchronized void send(RagSseEvent event) {
        // 发送新业务事件，先写入协议序列与短期回放。
        send(event, true);
    }

    /** Sends an event already read from the bounded replay store without appending it again. */
    // 发送已经保存的历史事件，不重复追加回放记录。
    public synchronized void sendReplay(RagSseEvent event) {
        // 发送历史事件，不重复写入协议序列或回放存储。
        send(event, false);
    }

    // 校验事件顺序，必要时先保存回放，再发送 SSE；终态事件会关闭传输。
    private void send(RagSseEvent event, boolean persistReplay) {
        // 读取线程安全的关闭标记，已关闭连接不再发送新事件。
        if (closed.get()) {
            // 将当前校验、权限或依赖失败转换为统一接口错误；将当前版本或生成权已变化的情况作为状态冲突处理。
            throw new ApiException(ErrorCode.STATE_CONFLICT, "SSE stream is already closed.");
        }
        // 新事件需要校验序列并保存回放，历史回放事件跳过再次追加。
        if (persistReplay) {
            // 先验证并追加协议事件，保证生命周期状态与序号顺序合法。
            stream.append(event);
            try {
                // 在实际发送前保存短期事件，便于连接恢复后按游标回放。
                replayStore.append(event);
            // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
            } catch (RuntimeException exception) {
                // 标记连接关闭，阻止之后继续发送事件。
                closed.set(true);
                // 将当前校验、权限或依赖失败转换为统一接口错误；把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
                throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                        "SSE replay storage is unavailable.");
            }
        }
        try {
            // 把事件按 SSE 标准格式发送给当前 HTTP 连接。
            emitter.send(SseEmitter.event()
                    .id(event.eventId())
                    .name(event.type().wireValue())
                    .data(event.data(), MediaType.APPLICATION_JSON));
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (IOException | IllegalStateException exception) {
            // 标记连接关闭，阻止之后继续发送事件。
            closed.set(true);
            // 将当前校验、权限或依赖失败转换为统一接口错误；把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE client connection is unavailable.");
        }
        // 终态事件发送成功后立即完成响应，不再接受新业务事件。
        if (event.type().terminal()) {
            // 终态事件发送完成后幂等关闭底层传输。
            complete();
        }
    }

    // 连接未关闭时发送 SSE 注释心跳，传输失败标记为关闭。
    public synchronized void heartbeat() {
        // 读取线程安全的关闭标记，已关闭连接不再发送新事件。
        if (closed.get()) {
            // 该分支已完成本轮处理，立即返回以免继续执行后续路径。
            return;
        }
        try {
            // 把事件按 SSE 标准格式发送给当前 HTTP 连接。
            emitter.send(SseEmitter.event().comment("heartbeat"));
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (IOException | IllegalStateException exception) {
            // 标记连接关闭，阻止之后继续发送事件。
            closed.set(true);
            // 将当前校验、权限或依赖失败转换为统一接口错误；把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE client connection is unavailable.");
        }
    }

    // 原子标记并幂等完成 SSE 响应，避免多条清理路径重复关闭。
    public synchronized void complete() {
        // 标记连接关闭，阻止之后继续发送事件。
        closed.set(true);
        // 以原子比较更新协调版本或一次性标记，避免竞争覆盖。
        if (transportCompleted.compareAndSet(false, true)) {
            // 终态事件发送完成后幂等关闭底层传输。
            emitter.complete();
        }
    }

    // 读取线程安全的传输关闭标记。
    public boolean isClosed() {
        // 读取线程安全的关闭标记，已关闭连接不再发送新事件。
        return closed.get();
    }

    // 提供已校验事件序列，供调用方判断是否已有终态。
    public RagSseStream stream() {
        // 返回已按协议验证的内存事件序列。
        return stream;
    }
}
