package com.example.smartmall.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;

import com.example.smartmall.rag.application.RagSseEmitterBridge;
import com.example.smartmall.rag.application.RagSseReplayStore;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.RagSseEventType;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class RagSseEmitterBridgeTests {

    private static final String TRACE = "01K80000000000000000000031";

    @Test
    void validatesAndSendsOrderedEventsThenCompletesOnTerminal() {
        SseEmitter emitter = mock(SseEmitter.class);
        RagSseEmitterBridge bridge = bridge(emitter);

        bridge.send(event("01K80000000000000000000032", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "session-1", "messageId", "message-1")));
        bridge.send(event("01K80000000000000000000033", RagSseEventType.STATUS, 1,
                Map.of("stage", "RETRIEVING")));
        bridge.send(event("01K80000000000000000000034", RagSseEventType.RETRIEVAL, 2,
                Map.of("count", 1, "durationMs", 4)));
        bridge.send(event("01K80000000000000000000035", RagSseEventType.STATUS, 3,
                Map.of("stage", "GENERATING")));
        bridge.send(event("01K80000000000000000000036", RagSseEventType.DONE, 4,
                Map.of("status", "COMPLETED", "messageId", "message-1", "durationMs", 8)));

        assertTrue(bridge.isClosed());
        assertEquals(5, bridge.stream().snapshot().size());
        verify(emitter).complete();
    }

    @Test
    void rejectsInvalidTransitionBeforeTransportSend() {
        SseEmitter emitter = mock(SseEmitter.class);
        RagSseEmitterBridge bridge = bridge(emitter);

        ApiException failure = assertThrows(ApiException.class, () -> bridge.send(
                event("01K80000000000000000000032", RagSseEventType.TOKEN, 0,
                        Map.of("sequence", 0, "text", "bad"))));

        assertEquals(ErrorCode.STATE_CONFLICT, failure.errorCode());
        assertFalse(bridge.isClosed());
    }

    @Test
    void mapsTransportFailureWithoutLeakingExceptionDetails() throws IOException {
        SseEmitter emitter = mock(SseEmitter.class);
        doThrow(new IOException("secret socket details")).when(emitter)
                .send(org.mockito.ArgumentMatchers.<SseEmitter.SseEventBuilder>any());
        RagSseEmitterBridge bridge = bridge(emitter);

        ApiException failure = assertThrows(ApiException.class, () -> bridge.send(
                event("01K80000000000000000000032", RagSseEventType.ACCEPTED, 0,
                        Map.of("sessionId", "session-1", "messageId", "message-1"))));

        assertEquals(ErrorCode.DEPENDENCY_UNAVAILABLE, failure.errorCode());
        assertFalse(failure.toString().contains("secret socket details"));
        assertTrue(bridge.isClosed());
    }

    @Test
    void completionAndTimeoutCallbacksCloseTheBridge() {
        SseEmitter emitter = new SseEmitter(Duration.ofSeconds(1).toMillis());
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(emitter);
        assertFalse(bridge.isClosed());

        bridge.complete();

        assertTrue(bridge.isClosed());
    }

    @Test
    void completesTransportOnceAfterReplayFailureAlreadyClosedTheBridge() {
        var emitter = mock(SseEmitter.class);
        var replay = mock(RagSseReplayStore.class);
        doThrow(new IllegalStateException("synthetic redis failure")).when(replay).append(any());
        var bridge = RagSseEmitterBridge.fromEmitter(emitter, replay);
        assertThrows(ApiException.class, () -> bridge.send(event("01K80000000000000000000032",
                RagSseEventType.ACCEPTED, 0, Map.of("sessionId", "s", "messageId", "m"))));
        bridge.complete();
        bridge.complete();
        verify(emitter).complete();
    }

    @Test
    void appendsLiveEventsToReplayStoreAndSendsHeartbeatComments() throws IOException {
        SseEmitter emitter = mock(SseEmitter.class);
        RagSseReplayStore replay = mock(RagSseReplayStore.class);
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(emitter, replay);

        bridge.send(event("01K80000000000000000000044", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "session-1", "messageId", "message-1")));
        bridge.heartbeat();

        verify(replay).append(event("01K80000000000000000000044", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "session-1", "messageId", "message-1")));
        verify(emitter, org.mockito.Mockito.times(2))
                .send(org.mockito.ArgumentMatchers.<SseEmitter.SseEventBuilder>any());
    }

    @Test
    void sendsReplayEventsWithoutAppendingThemAgain() throws IOException {
        SseEmitter emitter = mock(SseEmitter.class);
        RagSseReplayStore replay = mock(RagSseReplayStore.class);
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(emitter, replay);
        RagSseEvent accepted = event("01K80000000000000000000045", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "session-1", "messageId", "message-1"));

        bridge.sendReplay(accepted);
        bridge.complete();

        verify(replay, org.mockito.Mockito.never()).append(org.mockito.ArgumentMatchers.any());
        verify(emitter).send(org.mockito.ArgumentMatchers.<SseEmitter.SseEventBuilder>any());
        assertTrue(bridge.stream().snapshot().isEmpty());
    }

    private RagSseEmitterBridge bridge(SseEmitter emitter) {
        return RagSseEmitterBridge.fromEmitter(emitter);
    }

    private RagSseEvent event(String eventId, RagSseEventType type, long sequence, Map<String, Object> data) {
        return new RagSseEvent(eventId, type, sequence, TRACE, data);
    }

}
