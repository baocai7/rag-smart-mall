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
import java.util.concurrent.CancellationException;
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
        conversations.claimOrdinaryGeneration(request.sessionId(), assistant.messageNo(), owner);
        return openPersisted(request,owner,assistant,traceId,true,()->{});
    }

    /** The guide boundary has already committed the unique STREAMING claim. No new messages are appended here. */
    public SseEmitter openAdmitted(ChatStreamRequest request,ConversationOwner owner,ChatMessage assistant,Runnable checkGeneration) {
        return openPersisted(request,owner,assistant,Objects.requireNonNull(assistant.traceId()),true,checkGeneration);
    }

    private SseEmitter openPersisted(ChatStreamRequest request,ConversationOwner owner,ChatMessage assistant,String traceId,
            boolean alreadyClaimed,Runnable checkGeneration) {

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
            if (!hasTerminalEvent(bridge)) cancel(handle, disconnected);
        };
        bridge.emitter().onCompletion(close);
        bridge.emitter().onTimeout(close);
        bridge.emitter().onError(error -> close.run());

        try {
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
            RagStreamExecutionService.StreamHandle started = generation.start(owner, (token, sink) -> {
                try {
                    if (!alreadyClaimed) conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.PENDING,
                            ChatMessageStatus.STREAMING, "", 0, null);
                    checkGeneration.run();
                    if (alreadyClaimed) orchestration.run(request, owner, traceId, assistant, token, sink, bridge,
                            this::event,checkGeneration);
                    else orchestration.run(request, owner, traceId, assistant, token, sink, bridge,this::event);
                } catch (CancellationException exception) {
                    throw exception;
                } catch (RuntimeException exception) {
                    try {
                        if (!hasTerminalEvent(bridge)) {
                            failBeforeWorker(bridge, assistant.messageNo(), traceId);
                        }
                    } finally {
                        bridge.complete();
                    }
                }
            }, bridge::send);
            handle.set(started);
            started.onCancellation(() -> {
                if (!hasTerminalEvent(bridge)) transitionToCancelled(assistant.messageNo());
                bridge.complete();
                ScheduledFuture<?> task = heartbeat.get();
                if (task != null) task.cancel(false);
            });
            if (disconnected.get()) {
                started.cancel();
            }
        } catch (RuntimeException exception) {
            ScheduledFuture<?> task = heartbeat.get();
            if (task != null) task.cancel(false);
            failBeforeWorker(bridge, assistant.messageNo(), traceId);
            bridge.complete();
        }
        return bridge.emitter();
    }

    public SseEmitter replay(String traceId, String lastEventId, ConversationOwner owner) {
        return replay(traceId,lastEventId,owner,false);
    }

    /** Duplicate admission with no stored events is an ambiguous start, never an empty success or a new worker. */
    public SseEmitter replayAdmitted(String traceId,ConversationOwner owner) {
        return replay(traceId,null,owner,true);
    }

    private SseEmitter replay(String traceId,String lastEventId,ConversationOwner owner,boolean requireEvents) {
        validateLastEventId(lastEventId);
        RagOwnedAssistantStream authorized = conversations.findOwnedAssistantStream(traceId, owner);
        RagSseEmitterBridge bridge = emitters.open(streamProperties.timeout());
        List<com.example.smartmall.rag.domain.RagSseEvent> events;
        try {
            events = replayStore.replayAfter(authorized.traceId(), lastEventId);
        } catch (RagSseReplayWindowExpiredException exception) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "SSE replay window has expired. Reload the conversation.");
        } catch (RuntimeException exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE replay is temporarily unavailable.");
        }
        if (requireEvents && events.isEmpty()) throw new ApiException(ErrorCode.STATE_CONFLICT,
                "Guide generation was already claimed but replay is unavailable. Reload the conversation.");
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

    private void validateLastEventId(String lastEventId) {
        if (lastEventId != null && !lastEventId.isBlank()
                && !lastEventId.matches("[0-9A-HJKMNP-TV-Z]{26}")) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Last-Event-ID must be a valid event identifier.");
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

    private boolean hasTerminalEvent(RagSseEmitterBridge bridge) {
        var events = bridge.stream().snapshot();
        return !events.isEmpty() && events.getLast().type().terminal();
    }

    private void transitionToCancelled(String messageNo) {
        for (ChatMessageStatus expected : List.of(ChatMessageStatus.STREAMING, ChatMessageStatus.PENDING)) {
            try {
                conversations.transitionAssistantMessage(messageNo, expected, ChatMessageStatus.CANCELLED, "", 0, null);
                return;
            } catch (RuntimeException ignored) {
                // The worker may already have committed a terminal state.
            }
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
