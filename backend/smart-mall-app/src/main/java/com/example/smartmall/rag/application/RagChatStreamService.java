package com.example.smartmall.rag.application;

import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.RagSseEventType;
import com.example.smartmall.rag.domain.RagOwnedAssistantStream;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Owns HTTP/SSE admission, message persistence and the bounded worker lifecycle. */
@Service
public class RagChatStreamService {

    private final RagConversationOwnerResolver owners;
    private final RagConversationService conversations;
    private final RagGenerationExecutionService generation;
    private final RagChatOrchestrationService orchestration;
    private final RagSseEmitterFactory emitters;
    private final RagStreamExecutionProperties streamProperties;
    private final TraceIdGenerator ids;
    private final RagSseReplayStore replayStore;
    private final ScheduledExecutorService scheduler;
    private final RagSseProperties sseProperties;

    public RagChatStreamService(RagConversationOwnerResolver owners,
            RagConversationService conversations, RagGenerationExecutionService generation,
            RagChatOrchestrationService orchestration, RagSseEmitterFactory emitters,
            RagStreamExecutionProperties streamProperties,
            TraceIdGenerator ids) {
        this(owners, conversations, generation, orchestration, emitters, streamProperties, ids,
                RagSseReplayStore.noop(), null, new RagSseProperties(null, 200, null));
    }

    @Autowired
    public RagChatStreamService(RagConversationOwnerResolver owners,
            RagConversationService conversations, RagGenerationExecutionService generation,
            RagChatOrchestrationService orchestration, RagSseEmitterFactory emitters,
            RagStreamExecutionProperties streamProperties, TraceIdGenerator ids,
            RagSseReplayStore replayStore,
            @Qualifier("ragStreamScheduler") ScheduledExecutorService scheduler,
            RagSseProperties sseProperties) {
        this.owners = Objects.requireNonNull(owners, "owners");
        this.conversations = Objects.requireNonNull(conversations, "conversations");
        this.generation = Objects.requireNonNull(generation, "generation");
        this.orchestration = Objects.requireNonNull(orchestration, "orchestration");
        this.emitters = Objects.requireNonNull(emitters, "emitters");
        this.streamProperties = Objects.requireNonNull(streamProperties, "streamProperties");
        this.ids = Objects.requireNonNull(ids, "ids");
        this.replayStore = Objects.requireNonNull(replayStore, "replayStore");
        this.scheduler = scheduler;
        this.sseProperties = Objects.requireNonNull(sseProperties, "sseProperties");
    }

    public SseEmitter open(ChatStreamRequest request, HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        Objects.requireNonNull(request, "request");
        ConversationOwner owner = owners.resolve(httpRequest, httpResponse);
        String traceId = ids.next();
        conversations.appendMessage(request.sessionId(), owner, ChatSenderType.USER,
                request.message(), ChatMessageStatus.COMPLETED, traceId, 0, null);
        ChatMessage assistant = conversations.appendPendingAssistant(request.sessionId(), owner, traceId);

        RagSseEmitterBridge bridge = scheduler == null
                ? emitters.open(streamProperties.timeout())
                : emitters.open(streamProperties.timeout(), replayStore);
        AtomicReference<RagStreamExecutionService.StreamHandle> handle = new AtomicReference<>();
        AtomicBoolean disconnected = new AtomicBoolean();
        AtomicReference<ScheduledFuture<?>> heartbeat = new AtomicReference<>();
        Runnable close = () -> {
            ScheduledFuture<?> task = heartbeat.get();
            if (task != null) {
                task.cancel(false);
            }
            cancel(handle, disconnected);
        };
        bridge.emitter().onCompletion(close);
        bridge.emitter().onTimeout(close);
        bridge.emitter().onError(error -> close.run());

        if (scheduler != null) {
            heartbeat.set(scheduler.scheduleAtFixedRate(() -> {
                try {
                    bridge.heartbeat();
                } catch (RuntimeException exception) {
                    close.run();
                }
            }, sseProperties.heartbeatInterval().toMillis(), sseProperties.heartbeatInterval().toMillis(),
                    TimeUnit.MILLISECONDS));
        }

        bridge.send(event(traceId, RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", request.sessionId(), "messageId", assistant.messageNo())));
        try {
            RagStreamExecutionService.StreamHandle started = generation.start(owner, (token, sink) -> {
                conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.PENDING,
                        ChatMessageStatus.STREAMING, "", 0, null);
                orchestration.run(request, owner, traceId, assistant, token, sink, bridge,
                        this::event);
            }, bridge::send);
            handle.set(started);
            if (disconnected.get()) {
                started.cancel();
            }
        } catch (RuntimeException exception) {
            failBeforeWorker(bridge, assistant.messageNo(), traceId);
        }
        return bridge.emitter();
    }

    public SseEmitter replay(String traceId, String lastEventId, ConversationOwner owner) {
        RagOwnedAssistantStream authorized = conversations.findOwnedAssistantStream(traceId, owner);
        RagSseEmitterBridge bridge = emitters.open(streamProperties.timeout());
        List<com.example.smartmall.rag.domain.RagSseEvent> events;
        try {
            events = replayStore.replayAfter(authorized.traceId(), lastEventId);
        } catch (RuntimeException exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE replay is temporarily unavailable.");
        }
        for (var event : events) {
            validateReplayEvent(event, authorized);
            bridge.sendReplay(event);
        }
        bridge.complete();
        return bridge.emitter();
    }

    private void validateReplayEvent(RagSseEvent event, RagOwnedAssistantStream authorized) {
        if (event == null || event.data() == null || !authorized.traceId().equals(event.traceId())) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE replay is temporarily unavailable.");
        }
        if (event.type() == RagSseEventType.ACCEPTED
                && (!authorized.sessionNo().equals(String.valueOf(event.data().get("sessionId")))
                        || !authorized.messageNo().equals(String.valueOf(event.data().get("messageId"))))) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE replay is temporarily unavailable.");
        }
        if (event.type() == RagSseEventType.DONE
                && !authorized.messageNo().equals(String.valueOf(event.data().get("messageId")))) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE replay is temporarily unavailable.");
        }
    }

    private void failBeforeWorker(RagSseEmitterBridge bridge, String messageNo, String traceId) {
        transitionToFailed(messageNo, "Assistant stream could not be started.", "RAG_STREAM_REJECTED");
        if (!bridge.isClosed()) {
            bridge.send(event(traceId, RagSseEventType.ERROR, 1, Map.of(
                    "code", "RAG_STREAM_REJECTED", "message", "Assistant stream could not be started.",
                    "retryable", true, "traceId", traceId)));
        }
    }

    private void transitionToFailed(String messageNo, String content, String code) {
        try {
            conversations.transitionAssistantMessage(messageNo, ChatMessageStatus.STREAMING,
                    ChatMessageStatus.FAILED, content, 0, "{\"code\":\"" + code + "\"}");
            return;
        } catch (RuntimeException streamingTransitionFailed) {
            try {
                conversations.transitionAssistantMessage(messageNo, ChatMessageStatus.PENDING,
                        ChatMessageStatus.FAILED, content, 0, "{\"code\":\"" + code + "\"}");
            } catch (RuntimeException ignored) {
                // Preserve the original transport/provider failure and avoid leaking it to SSE.
            }
        }
    }

    private void cancel(AtomicReference<RagStreamExecutionService.StreamHandle> handle,
            AtomicBoolean disconnected) {
        disconnected.set(true);
        RagStreamExecutionService.StreamHandle value = handle.get();
        if (value != null && !value.isCancelled()) {
            value.cancel();
        }
    }

    private RagSseEvent event(String traceId, RagSseEventType type, long sequence,
            Map<String, Object> data) {
        return new RagSseEvent(ids.next(), type, sequence, traceId, data);
    }
}
