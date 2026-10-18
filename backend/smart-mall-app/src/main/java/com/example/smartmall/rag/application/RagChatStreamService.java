package com.example.smartmall.rag.application;

import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.RagSseEventType;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Owns the first HTTP/SSE slice: owner/session validation, message admission and a bounded
 * worker lifecycle. Retrieval and provider orchestration deliberately remain the next slice.
 */
@Service
public class RagChatStreamService {

    private static final String NOT_READY_CODE = "RAG_ORCHESTRATION_NOT_READY";
    private static final String NOT_READY_MESSAGE =
            "Assistant retrieval and provider orchestration is not available yet.";

    private final RagConversationOwnerResolver owners;
    private final RagConversationService conversations;
    private final RagGenerationExecutionService generation;
    private final RagSseEmitterFactory emitters;
    private final RagStreamExecutionProperties streamProperties;
    private final TraceIdGenerator ids;

    public RagChatStreamService(RagConversationOwnerResolver owners,
            RagConversationService conversations, RagGenerationExecutionService generation,
            RagSseEmitterFactory emitters, RagStreamExecutionProperties streamProperties,
            TraceIdGenerator ids) {
        this.owners = Objects.requireNonNull(owners, "owners");
        this.conversations = Objects.requireNonNull(conversations, "conversations");
        this.generation = Objects.requireNonNull(generation, "generation");
        this.emitters = Objects.requireNonNull(emitters, "emitters");
        this.streamProperties = Objects.requireNonNull(streamProperties, "streamProperties");
        this.ids = Objects.requireNonNull(ids, "ids");
    }

    public SseEmitter open(ChatStreamRequest request, HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        Objects.requireNonNull(request, "request");
        ConversationOwner owner = owners.resolve(httpRequest, httpResponse);
        String traceId = ids.next();
        conversations.appendMessage(request.sessionId(), owner, ChatSenderType.USER,
                request.message(), ChatMessageStatus.COMPLETED, traceId, 0, null);
        ChatMessage assistant = conversations.appendPendingAssistant(request.sessionId(), owner, traceId);

        RagSseEmitterBridge bridge = emitters.open(streamProperties.timeout());
        AtomicReference<RagStreamExecutionService.StreamHandle> handle = new AtomicReference<>();
        bridge.emitter().onCompletion(() -> cancel(handle));
        bridge.emitter().onTimeout(() -> cancel(handle));
        bridge.emitter().onError(error -> cancel(handle));

        bridge.send(event(traceId, RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", request.sessionId(), "messageId", assistant.messageNo())));
        try {
            handle.set(generation.start(owner, (token, sink) -> runAdmissionOnly(traceId,
                    assistant, token, sink, bridge), bridge::send));
        } catch (RuntimeException exception) {
            failBeforeWorker(bridge, assistant.messageNo(), traceId);
        }
        return bridge.emitter();
    }

    private void runAdmissionOnly(String traceId, ChatMessage assistant,
            RagStreamExecutionService.CancellationToken token,
            java.util.function.Consumer<RagSseEvent> sink, RagSseEmitterBridge bridge) {
        try {
            conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.PENDING,
                    ChatMessageStatus.STREAMING, "", 0, null);
            sink.accept(event(traceId, RagSseEventType.STATUS, 1, Map.of("stage", "RETRIEVING")));
            token.throwIfCancelled();
            conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                    ChatMessageStatus.FAILED, NOT_READY_MESSAGE, 0,
                    "{\"code\":\"" + NOT_READY_CODE + "\"}");
            sink.accept(event(traceId, RagSseEventType.ERROR, 2, Map.of(
                    "code", NOT_READY_CODE, "message", NOT_READY_MESSAGE,
                    "retryable", true, "traceId", traceId)));
        } catch (CancellationException exception) {
            safelyCancel(assistant.messageNo());
            throw exception;
        } catch (RuntimeException exception) {
            safelyFail(assistant.messageNo());
            if (!bridge.isClosed()) {
                sink.accept(event(traceId, RagSseEventType.ERROR, 2, Map.of(
                        "code", "RAG_STREAM_FAILED", "message", "Assistant stream failed.",
                        "retryable", true, "traceId", traceId)));
            }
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

    private void safelyCancel(String messageNo) {
        try {
            conversations.transitionAssistantMessage(messageNo, ChatMessageStatus.STREAMING,
                    ChatMessageStatus.CANCELLED, "", 0, null);
        } catch (RuntimeException ignored) {
            // The connection may close after the state transition has already won the race.
        }
    }

    private void safelyFail(String messageNo) {
        transitionToFailed(messageNo, "Assistant stream failed.", "RAG_STREAM_FAILED");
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

    private void cancel(AtomicReference<RagStreamExecutionService.StreamHandle> handle) {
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
