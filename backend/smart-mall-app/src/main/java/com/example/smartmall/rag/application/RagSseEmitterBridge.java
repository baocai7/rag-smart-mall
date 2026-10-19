package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.RagSseStream;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.io.IOException;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Ordered Spring MVC SSE transport for validated RAG events.
 *
 * <p>The bridge deliberately owns no retrieval, model, or persistence workflow. The caller
 * must produce events in the provider-neutral contract; this class validates the state machine,
 * serializes sends, and turns disconnect/transport failures into a terminal transport state.</p>
 */
public final class RagSseEmitterBridge {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(15);

    private final SseEmitter emitter;
    private final RagSseReplayStore replayStore;
    private final RagSseStream stream = new RagSseStream();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicBoolean transportCompleted = new AtomicBoolean();

    private RagSseEmitterBridge(SseEmitter emitter, RagSseReplayStore replayStore) {
        this.emitter = Objects.requireNonNull(emitter, "emitter");
        this.replayStore = Objects.requireNonNull(replayStore, "replayStore");
        emitter.onCompletion(() -> { closed.set(true); transportCompleted.set(true); });
        emitter.onTimeout(() -> closed.set(true));
        emitter.onError(error -> closed.set(true));
    }

    public static RagSseEmitterBridge open() {
        return open(DEFAULT_TIMEOUT);
    }

    public static RagSseEmitterBridge open(Duration timeout) {
        return open(timeout, RagSseReplayStore.noop());
    }

    public static RagSseEmitterBridge open(Duration timeout, RagSseReplayStore replayStore) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()
                || timeout.compareTo(Duration.ofMinutes(5)) > 0) {
            throw new IllegalArgumentException("SSE timeout must be between 1ms and 5 minutes.");
        }
        return new RagSseEmitterBridge(new SseEmitter(timeout.toMillis()), replayStore);
    }

    /** Wrap an emitter created by a controller when the endpoint owns timeout configuration. */
    public static RagSseEmitterBridge fromEmitter(SseEmitter emitter) {
        return fromEmitter(emitter, RagSseReplayStore.noop());
    }

    public static RagSseEmitterBridge fromEmitter(SseEmitter emitter, RagSseReplayStore replayStore) {
        return new RagSseEmitterBridge(emitter, replayStore);
    }

    public SseEmitter emitter() {
        return emitter;
    }

    public synchronized void send(RagSseEvent event) {
        send(event, true);
    }

    /** Sends an event already read from the bounded replay store without appending it again. */
    public synchronized void sendReplay(RagSseEvent event) {
        send(event, false);
    }

    private void send(RagSseEvent event, boolean persistReplay) {
        if (closed.get()) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "SSE stream is already closed.");
        }
        if (persistReplay) {
            stream.append(event);
            try {
                replayStore.append(event);
            } catch (RuntimeException exception) {
                closed.set(true);
                throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                        "SSE replay storage is unavailable.");
            }
        }
        try {
            emitter.send(SseEmitter.event()
                    .id(event.eventId())
                    .name(event.type().wireValue())
                    .data(event.data(), MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException exception) {
            closed.set(true);
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE client connection is unavailable.");
        }
        if (event.type().terminal()) {
            complete();
        }
    }

    public synchronized void heartbeat() {
        if (closed.get()) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().comment("heartbeat"));
        } catch (IOException | IllegalStateException exception) {
            closed.set(true);
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "SSE client connection is unavailable.");
        }
    }

    public synchronized void complete() {
        closed.set(true);
        if (transportCompleted.compareAndSet(false, true)) {
            emitter.complete();
        }
    }

    public boolean isClosed() {
        return closed.get();
    }

    public RagSseStream stream() {
        return stream;
    }
}
