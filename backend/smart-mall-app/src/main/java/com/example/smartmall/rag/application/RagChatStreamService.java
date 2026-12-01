// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import com.example.smartmall.rag.api.ChatStreamRequest;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ChatMessage;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ChatMessageStatus;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ChatSenderType;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagSseEventType;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagOwnedAssistantStream;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ErrorCode;
// 为会话、消息和事件生成可公开关联的外部标识。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 读取请求中的归属凭据及来源头。
import jakarta.servlet.http.HttpServletRequest;
// 向响应写入 Cookie 或本轮消息关联头。
import jakarta.servlet.http.HttpServletResponse;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.List;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Map;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Objects;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.CancellationException;
// 引入原子变量，协调流任务、取消和清理之间的跨线程竞争。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入原子变量，协调流任务、取消和清理之间的跨线程竞争。
import java.util.concurrent.atomic.AtomicReference;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.ScheduledExecutorService;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.ScheduledFuture;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.TimeUnit;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import org.springframework.beans.factory.annotation.Autowired;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import org.springframework.beans.factory.annotation.Qualifier;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 使用 Spring MVC 的 SSE 发射器维持流式 HTTP 响应。
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Owns HTTP/SSE admission, message persistence and the bounded worker lifecycle. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 管理 HTTP/SSE 准入、消息落库、心跳、后台任务取消以及短期事件回放。
public class RagChatStreamService {

    // 保存当前会话归属解析器。
    private final RagConversationOwnerResolver owners;
    // 保存会话及消息持久化边界。
    private final RagConversationService conversations;
    // 保存在后台入队前获取并发许可的生成服务。
    private final RagGenerationExecutionService generation;
    // 保存RAG 生成编排器。
    private final RagChatOrchestrationService orchestration;
    // 保存SSE 桥接器工厂。
    private final RagSseEmitterFactory emitters;
    // 保存流任务超时与资源配置。
    private final RagStreamExecutionProperties streamProperties;
    // 保存可排序外部标识生成器。
    private final TraceIdGenerator ids;
    // 保存短期 SSE 回放存储。
    private final RagSseReplayStore replayStore;
    // 保存超时与心跳调度器。
    private final ScheduledExecutorService scheduler;
    // 保存SSE 心跳和回放配置。
    private final RagSseProperties sseProperties;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagChatStreamService(RagConversationOwnerResolver owners,
            RagConversationService conversations, RagGenerationExecutionService generation,
            RagChatOrchestrationService orchestration, RagSseEmitterFactory emitters,
            RagStreamExecutionProperties streamProperties,
            TraceIdGenerator ids) {
        // 补齐本重载缺省的依赖或可选字段，复用完整构造器。
        this(owners, conversations, generation, orchestration, emitters, streamProperties, ids,
                RagSseReplayStore.noop(), null, new RagSseProperties(null, 200, null));
    }

    // 指定 Spring 运行时使用的完整依赖构造器。
    @Autowired
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagChatStreamService(RagConversationOwnerResolver owners,
            RagConversationService conversations, RagGenerationExecutionService generation,
            RagChatOrchestrationService orchestration, RagSseEmitterFactory emitters,
            RagStreamExecutionProperties streamProperties, TraceIdGenerator ids,
            RagSseReplayStore replayStore,
            @Qualifier("ragStreamScheduler") ScheduledExecutorService scheduler,
            RagSseProperties sseProperties) {
        // 装配当前会话归属解析器。
        this.owners = Objects.requireNonNull(owners, "owners");
        // 装配会话及消息持久化边界。
        this.conversations = Objects.requireNonNull(conversations, "conversations");
        // 装配在后台入队前获取并发许可的生成服务。
        this.generation = Objects.requireNonNull(generation, "generation");
        // 装配RAG 生成编排器。
        this.orchestration = Objects.requireNonNull(orchestration, "orchestration");
        // 装配SSE 桥接器工厂。
        this.emitters = Objects.requireNonNull(emitters, "emitters");
        // 装配流任务超时与资源配置。
        this.streamProperties = Objects.requireNonNull(streamProperties, "streamProperties");
        // 装配可排序外部标识生成器。
        this.ids = Objects.requireNonNull(ids, "ids");
        // 装配短期 SSE 回放存储。
        this.replayStore = Objects.requireNonNull(replayStore, "replayStore");
        // 装配超时与心跳调度器。
        this.scheduler = scheduler;
        // 装配SSE 心跳和回放配置。
        this.sseProperties = Objects.requireNonNull(sseProperties, "sseProperties");
    }

    // 创建或接入当前 SSE 流；请求入口先保存消息并领取生成权。
    public SseEmitter open(ChatStreamRequest request, HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        // 要求必需输入或依赖存在，避免在业务途中出现空指针。
        Objects.requireNonNull(request, "request");
        // 读取本次会话归属凭据，作为本轮后续校验和返回的依据。
        ConversationOwner owner = owners.resolve(httpRequest, httpResponse);
        // 读取贯穿消息、事件和追踪的关联号，作为本轮后续校验和返回的依据。
        String traceId = ids.next();
        // 保存本轮用户消息，分配有序消息身份并固定关联追踪号。
        conversations.appendMessage(request.sessionId(), owner, ChatSenderType.USER,
                request.message(), ChatMessageStatus.COMPLETED, traceId, 0, null);
        // 读取已落库的助手消息，作为本轮后续校验和返回的依据。
        ChatMessage assistant = conversations.appendPendingAssistant(request.sessionId(), owner, traceId);
        // 在排队前持久化领取普通聊天生成权，避免工作线程重复准入。
        conversations.claimOrdinaryGeneration(request.sessionId(), assistant.messageNo(), owner);
        // 使用已经落库并领取的助手消息建立 SSE 与后台任务。
        return openPersisted(request,owner,assistant,traceId,true,()->{});
    }

    /** The guide boundary has already committed the unique STREAMING claim. No new messages are appended here. */
    // 复用已提交且已领取的导购消息启动传输，不重复追加消息。
    public SseEmitter openAdmitted(ChatStreamRequest request,ConversationOwner owner,ChatMessage assistant,Runnable checkGeneration) {
        // 使用已经落库并领取的助手消息建立 SSE 与后台任务。
        return openPersisted(request,owner,assistant,Objects.requireNonNull(assistant.traceId()),true,checkGeneration);
    }

    // 为已落库消息建立心跳、取消回调和工作任务，收敛传输启动失败。
    private SseEmitter openPersisted(ChatStreamRequest request,ConversationOwner owner,ChatMessage assistant,String traceId,
            boolean alreadyClaimed,Runnable checkGeneration) {

        // 读取有序 SSE 传输桥接器，作为本轮后续校验和返回的依据。
        RagSseEmitterBridge bridge = scheduler == null
                ? emitters.open(streamProperties.timeout())
                : emitters.open(streamProperties.timeout(), replayStore);
        // 初始化当前后台任务的取消与等待句柄，由参与工作与清理的线程原子更新。
        AtomicReference<RagStreamExecutionService.StreamHandle> handle = new AtomicReference<>();
        // 初始化记录连接先于任务句柄断开的标记，由参与工作与清理的线程原子更新。
        AtomicBoolean disconnected = new AtomicBoolean();
        // 初始化当前心跳调度任务的原子引用，由参与工作与清理的线程原子更新。
        AtomicReference<ScheduledFuture<?>> heartbeat = new AtomicReference<>();
        // 读取断连时停止心跳并取消未终结工作的回调，作为本轮后续校验和返回的依据。
        Runnable close = () -> {
            // 读取可能尚未登记的心跳任务引用；随后判空并取消，避免连接结束后继续发心跳。
            ScheduledFuture<?> task = heartbeat.get();
            // 只有成功登记了后台或调度任务时才尝试取消它。
            if (task != null) {
                // 取消调度任务，保留当前已经执行的调度回调。
                task.cancel(false);
            }
            // 已有终态时不再把结果改成取消或启动失败。
            if (!hasTerminalEvent(bridge)) cancel(handle, disconnected);
        };
        // 响应结束时执行统一断连清理，停止心跳并检查是否需取消工作。
        bridge.emitter().onCompletion(close);
        // HTTP 超时走同一清理入口，避免遗留后台生成。
        bridge.emitter().onTimeout(close);
        // 底层传输异常也触发关闭标记或统一断连清理。
        bridge.emitter().onError(error -> close.run());

        try {
            // 启用调度器时建立周期心跳；测试或简化构造路径可不带调度器。
            if (scheduler != null) {
                // 按配置周期发送心跳，异常时走统一断连清理；登记截止取消任务，避免后台流无限占用资源。
                heartbeat.set(scheduler.scheduleAtFixedRate(() -> {
                    try {
                        // 发送不参与业务序号的 SSE 注释心跳。
                        bridge.heartbeat();
                    // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
                    } catch (RuntimeException exception) {
                        // 心跳或传输失败时使用统一清理回调终止连接相关工作。
                        close.run();
                    }
                }, sseProperties.heartbeatInterval().toMillis(), sseProperties.heartbeatInterval().toMillis(),
                        TimeUnit.MILLISECONDS));
            }
            // 发送已接受事件，告知前端本次会话和助手消息身份。
            bridge.send(event(traceId, RagSseEventType.ACCEPTED, 0,
                    Map.of("sessionId", request.sessionId(), "messageId", assistant.messageNo())));
            // 启动持有并发许可的生成任务并取得句柄，用于稍后的取消、完成等待和资源释放。
            RagStreamExecutionService.StreamHandle started = generation.start(owner, (token, sink) -> {
                try {
                    // 按预期状态迁移助手消息，避免并发终态相互覆盖。
                    if (!alreadyClaimed) conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.PENDING,
                            ChatMessageStatus.STREAMING, "", 0, null);
                    // 在产生模型调用或提交结果前复核生成权与当前导购状态。
                    checkGeneration.run();
                    // 复用已持久化生成权，带当前导购检查运行编排。
                    if (alreadyClaimed) orchestration.run(request, owner, traceId, assistant, token, sink, bridge,
                            this::event,checkGeneration);
                    // 普通调用使用默认编排入口，不额外注入导购栅栏。
                    else orchestration.run(request, owner, traceId, assistant, token, sink, bridge,this::event);
                // 保留取消语义向上传播，让调用方执行统一清理。
                } catch (CancellationException exception) {
                    // 保留原始业务或取消异常，交给上层统一响应与资源清理。
                    throw exception;
                // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
                } catch (RuntimeException exception) {
                    try {
                        // 已有终态时不再把结果改成取消或启动失败。
                        if (!hasTerminalEvent(bridge)) {
                            // 任务尚未正常运行时保存启动失败事实，并通知前端可重试。
                            failBeforeWorker(bridge, assistant.messageNo(), traceId);
                        }
                    // 无论工作成功、失败或取消，都执行此处登记的资源清理。
                    } finally {
                        // 终态事件发送完成后幂等关闭底层传输。
                        bridge.complete();
                    }
                }
            }, bridge::send);
            // 公布已创建句柄，先前断连标记随后会触发补偿取消。
            handle.set(started);
            // 注册取消后清理逻辑，停止心跳并把未终结消息转为取消。
            started.onCancellation(() -> {
                // 已有终态时不再把结果改成取消或启动失败。
                if (!hasTerminalEvent(bridge)) transitionToCancelled(assistant.messageNo());
                // 终态事件发送完成后幂等关闭底层传输。
                bridge.complete();
                // 读取可能尚未登记的心跳任务引用；随后判空并取消，避免连接结束后继续发心跳。
                ScheduledFuture<?> task = heartbeat.get();
                // 只有成功登记了后台或调度任务时才尝试取消它。
                if (task != null) task.cancel(false);
            });
            // 连接可能先于句柄建立而断开，需要补偿取消新任务。
            if (disconnected.get()) {
                // 若连接已先断开，立即取消刚启动的任务。
                started.cancel();
            }
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (RuntimeException exception) {
            // 读取可能尚未登记的心跳任务引用；随后判空并取消，避免连接结束后继续发心跳。
            ScheduledFuture<?> task = heartbeat.get();
            // 只有成功登记了后台或调度任务时才尝试取消它。
            if (task != null) task.cancel(false);
            // 任务尚未正常运行时保存启动失败事实，并通知前端可重试。
            failBeforeWorker(bridge, assistant.messageNo(), traceId);
            // 终态事件发送完成后幂等关闭底层传输。
            bridge.complete();
        }
        // 返回底层 SSE 发射器作为当前 HTTP 流式响应。
        return bridge.emitter();
    }

    // 授权当前流的归属后读取游标之后的事件，校验身份并顺序回放。
    public SseEmitter replay(String traceId, String lastEventId, ConversationOwner owner) {
        // 复用同一归属授权和游标回放流程，参数决定是否必须已有事件。
        return replay(traceId,lastEventId,owner,false);
    }

    /** Duplicate admission with no stored events is an ambiguous start, never an empty success or a new worker. */
    // 对重复导购准入只回放已有事件；没有事件时报告冲突，不再启动任务。
    public SseEmitter replayAdmitted(String traceId,ConversationOwner owner) {
        // 复用同一归属授权和游标回放流程，参数决定是否必须已有事件。
        return replay(traceId,null,owner,true);
    }

    // 授权当前流的归属后读取游标之后的事件，校验身份并顺序回放。
    private SseEmitter replay(String traceId,String lastEventId,ConversationOwner owner,boolean requireEvents) {
        // 先验证断线续传游标格式，再访问回放存储。
        validateLastEventId(lastEventId);
        // 读取经当前归属验证的助手流身份，作为本轮后续校验和返回的依据。
        RagOwnedAssistantStream authorized = conversations.findOwnedAssistantStream(traceId, owner);
        // 读取有序 SSE 传输桥接器，作为本轮后续校验和返回的依据。
        RagSseEmitterBridge bridge = emitters.open(streamProperties.timeout());
        // 声明协议事件工厂或已保存事件，由随后受保护的调用赋值。
        List<com.example.smartmall.rag.domain.RagSseEvent> events;
        try {
            // 读取协议事件工厂或已保存事件，作为本轮后续校验和返回的依据。
            events = replayStore.replayAfter(authorized.traceId(), lastEventId);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (RagSseReplayWindowExpiredException exception) {
            // 将当前校验、权限或依赖失败转换为统一接口错误；将当前版本或生成权已变化的情况作为状态冲突处理。
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "SSE replay window has expired. Reload the conversation.");
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (RuntimeException exception) {
            // 将当前校验、权限或依赖失败转换为统一接口错误；把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE replay is temporarily unavailable.");
        }
        // 将当前校验、权限或依赖失败转换为统一接口错误；将当前版本或生成权已变化的情况作为状态冲突处理。
        if (requireEvents && events.isEmpty()) throw new ApiException(ErrorCode.STATE_CONFLICT,
                "Guide generation was already claimed but replay is unavailable. Reload the conversation.");
        // 按持久化顺序遍历待回放事件。
        for (var event : events) {
            // 核对回放事件属于当前已授权的会话、助手消息和追踪号。
            validateReplayEvent(event, authorized);
            // 发送已有事件但不再写回回放存储。
            bridge.sendReplay(event);
        }
        // 终态事件发送完成后幂等关闭底层传输。
        bridge.complete();
        // 返回底层 SSE 发射器作为当前 HTTP 流式响应。
        return bridge.emitter();
    }

    // 核对事件追踪、接受事件会话与消息、完成事件消息，拒绝交叉流数据。
    private void validateReplayEvent(RagSseEvent event, RagOwnedAssistantStream authorized) {
        // 回放事件必须非空、有载荷，并属于本次已授权追踪号。
        if (event == null || event.data() == null || !authorized.traceId().equals(event.traceId())) {
            // 将当前校验、权限或依赖失败转换为统一接口错误；把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE replay is temporarily unavailable.");
        }
        // 发送已接受事件，告知前端本次会话和助手消息身份。
        if (event.type() == RagSseEventType.ACCEPTED
                && (!authorized.sessionNo().equals(String.valueOf(event.data().get("sessionId")))
                        || !authorized.messageNo().equals(String.valueOf(event.data().get("messageId"))))) {
            // 将当前校验、权限或依赖失败转换为统一接口错误；把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE replay is temporarily unavailable.");
        }
        // 发送完成终态及消息身份，本轮传输随后关闭。
        if (event.type() == RagSseEventType.DONE
                && !authorized.messageNo().equals(String.valueOf(event.data().get("messageId")))) {
            // 将当前校验、权限或依赖失败转换为统一接口错误；把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE replay is temporarily unavailable.");
        }
    }

    // 检查断线续传游标格式，避免无效游标进入回放存储。
    private void validateLastEventId(String lastEventId) {
        // 非空 Last-Event-ID 必须使用合法的外部事件编号格式。
        if (lastEventId != null && !lastEventId.isBlank()
                && !lastEventId.matches("[0-9A-HJKMNP-TV-Z]{26}")) {
            // 将当前校验、权限或依赖失败转换为统一接口错误。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Last-Event-ID must be a valid event identifier.");
        }
    }

    // 后台任务启动失败时把消息标为失败并发送可重试错误。
    private void failBeforeWorker(RagSseEmitterBridge bridge, String messageNo, String traceId) {
        // 将仍未结束的助手消息标记为失败，保留稳定错误码。
        transitionToFailed(messageNo, "Assistant stream could not be started.", "RAG_STREAM_REJECTED");
        // 传输仍打开时才通知前端任务启动失败。
        if (!bridge.isClosed()) {
            // 发送明确错误码、说明和是否允许重试的失败事件。
            bridge.send(event(traceId, RagSseEventType.ERROR, 1, Map.of(
                    "code", "RAG_STREAM_REJECTED", "message", "Assistant stream could not be started.",
                    "retryable", true, "traceId", traceId)));
        }
    }

    // 检查内存事件快照的最后一项是否已是终态，避免重复取消或失败。
    private boolean hasTerminalEvent(RagSseEmitterBridge bridge) {
        // 按既有顺序转换协议事件工厂或已保存事件，保留本轮输入中已校验的事实。
        var events = bridge.stream().snapshot();
        // 只有非空事件集合的最后一项为终态，才认为本轮已完成。
        return !events.isEmpty() && events.getLast().type().terminal();
    }

    // 依次尝试从生成中或待生成状态迁移到取消，容忍其他线程已完成。
    private void transitionToCancelled(String messageNo) {
        // 依次尝试终结生成中与待生成消息，容忍状态竞争。
        for (ChatMessageStatus expected : List.of(ChatMessageStatus.STREAMING, ChatMessageStatus.PENDING)) {
            try {
                // 按预期状态迁移助手消息，避免并发终态相互覆盖。
                conversations.transitionAssistantMessage(messageNo, expected, ChatMessageStatus.CANCELLED, "", 0, null);
                // 该分支已完成本轮处理，立即返回以免继续执行后续路径。
                return;
            // 容忍其他线程已抢先完成终态或清理，避免覆盖原始结果。
            } catch (RuntimeException ignored) {
                // The worker may already have committed a terminal state.
            }
        }
    }

    // 先尝试终结生成中消息，再尝试待生成消息，保留原始传输异常。
    private void transitionToFailed(String messageNo, String content, String code) {
        try {
            // 按预期状态迁移助手消息，避免并发终态相互覆盖。
            conversations.transitionAssistantMessage(messageNo, ChatMessageStatus.STREAMING,
                    ChatMessageStatus.FAILED, content, 0, "{\"code\":\"" + code + "\"}");
            // 该分支已完成本轮处理，立即返回以免继续执行后续路径。
            return;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (RuntimeException streamingTransitionFailed) {
            try {
                // 按预期状态迁移助手消息，避免并发终态相互覆盖。
                conversations.transitionAssistantMessage(messageNo, ChatMessageStatus.PENDING,
                        ChatMessageStatus.FAILED, content, 0, "{\"code\":\"" + code + "\"}");
            // 容忍其他线程已抢先完成终态或清理，避免覆盖原始结果。
            } catch (RuntimeException ignored) {
                // Preserve the original transport/provider failure and avoid leaking it to SSE.
            }
        }
    }

    // 记录断连标记，并取消已创建且尚未取消的工作句柄。
    private void cancel(AtomicReference<RagStreamExecutionService.StreamHandle> handle,
            AtomicBoolean disconnected) {
        // 先记录断连事实，即使任务句柄尚未创建也不会丢失取消意图。
        disconnected.set(true);
        // 读取可能尚未登记的后台任务句柄；后续仅在非空时请求取消。
        RagStreamExecutionService.StreamHandle value = handle.get();
        // 只有任务句柄已经建立且尚未取消时才补偿取消。
        if (value != null && !value.isCancelled()) {
            // 取消已创建的后台工作，释放其关联资源。
            value.cancel();
        }
    }

    // 给协议事件分配独立事件 ID，同时保留同流序号与追踪号。
    private RagSseEvent event(String traceId, RagSseEventType type, long sequence,
            Map<String, Object> data) {
        // 生成独立事件 ID，并固定协议类型、同流序号、追踪和载荷。
        return new RagSseEvent(ids.next(), type, sequence, traceId, data);
    }
}
