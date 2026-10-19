package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.rag.application.RagChatStreamService;
import com.example.smartmall.rag.application.RagChatOrchestrationService;
import com.example.smartmall.rag.application.RagConversationOwnerResolver;
import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.rag.application.RagGenerationExecutionService;
import com.example.smartmall.rag.application.RagSseEmitterBridge;
import com.example.smartmall.rag.application.RagSseEmitterFactory;
import com.example.smartmall.rag.application.RagSseProperties;
import com.example.smartmall.rag.application.RagSseReplayStore;
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
import com.example.smartmall.rag.application.RagStreamExecutionService;
import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagConcurrencyAdmission;
import com.example.smartmall.rag.domain.RagOwnedAssistantStream;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.RagSseEventType;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class RagChatStreamServiceTests {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService scheduler = new ScheduledThreadPoolExecutor(1);

    @AfterEach
    void stopExecutors() {
        executor.shutdownNow();
        scheduler.shutdownNow();
    }

    @Test
    void admitsOwnerAndPersistsUserAndPendingAssistantBeforeWorker() {
        RagConversationOwnerResolver owners = mock(RagConversationOwnerResolver.class);
        RagConversationService conversations = mock(RagConversationService.class);
        RagGenerationExecutionService generation = mock(RagGenerationExecutionService.class);
        RagChatOrchestrationService orchestration = mock(RagChatOrchestrationService.class);
        RagSseEmitterFactory factory = mock(RagSseEmitterFactory.class);
        ConversationOwner owner = new ConversationOwner(42L, null);
        when(owners.resolve(any(), any())).thenReturn(owner);
        when(conversations.appendMessage(any(), any(), any(), any(), any(), any(), any(Integer.class), any()))
                .thenReturn(message("01K80000000000000000000041", ChatSenderType.USER,
                        ChatMessageStatus.COMPLETED));
        when(conversations.appendPendingAssistant(any(), any(), any()))
                .thenReturn(message("01K80000000000000000000042", ChatSenderType.ASSISTANT,
                        ChatMessageStatus.PENDING));
        SseEmitter transport = mock(SseEmitter.class);
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(transport);
        when(factory.open(any())).thenReturn(bridge);
        RagStreamExecutionService.StreamHandle handle = mock(RagStreamExecutionService.StreamHandle.class);
        when(generation.start(any(), any(), any())).thenReturn(handle);

        RagChatStreamService service = new RagChatStreamService(owners, conversations, generation, orchestration, factory,
                new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1),
                new TraceIdGenerator(Clock.systemUTC(), new java.security.SecureRandom()));

        service.open(new ChatStreamRequest("01K80000000000000000000031", "hello", null, null),
                new MockHttpServletRequest(), new MockHttpServletResponse());

        verify(conversations).appendMessage(eq("01K80000000000000000000031"), eq(owner),
                eq(ChatSenderType.USER), eq("hello"), eq(ChatMessageStatus.COMPLETED), any(), eq(0), isNull());
        verify(conversations).appendPendingAssistant(eq("01K80000000000000000000031"), eq(owner), any());
        assertThat(bridge.stream().snapshot()).extracting(event -> event.type())
                .containsExactly(RagSseEventType.ACCEPTED);
    }

    @Test
    void workerFailsClosedUntilRetrievalOrchestrationIsConnected() throws Exception {
        RagConversationOwnerResolver owners = mock(RagConversationOwnerResolver.class);
        RagConversationService conversations = mock(RagConversationService.class);
        RagChatOrchestrationService orchestration = mock(RagChatOrchestrationService.class);
        RagConcurrencyAdmission admission = mock(RagConcurrencyAdmission.class);
        RagConcurrencyAdmission.Permit permit = mock(RagConcurrencyAdmission.Permit.class);
        RagSseEmitterFactory factory = mock(RagSseEmitterFactory.class);
        ConversationOwner owner = new ConversationOwner(null, new byte[32]);
        when(owners.resolve(any(), any())).thenReturn(owner);
        when(conversations.appendMessage(any(), any(), any(), any(), any(), any(), any(Integer.class), any()))
                .thenReturn(message("01K80000000000000000000043", ChatSenderType.USER,
                        ChatMessageStatus.COMPLETED));
        when(conversations.appendPendingAssistant(any(), any(), any()))
                .thenReturn(message("01K80000000000000000000044", ChatSenderType.ASSISTANT,
                        ChatMessageStatus.PENDING));
        when(admission.acquire(owner)).thenReturn(permit);
        SseEmitter transport = mock(SseEmitter.class);
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(transport);
        when(factory.open(any())).thenReturn(bridge);
        doAnswer(invocation -> {
            ChatMessage assistant = invocation.getArgument(3);
            @SuppressWarnings("unchecked")
            java.util.function.Consumer<com.example.smartmall.rag.domain.RagSseEvent> sink = invocation.getArgument(5);
            RagChatOrchestrationService.EventFactory eventFactory = invocation.getArgument(7);
            String traceId = invocation.getArgument(2);
            sink.accept(eventFactory.create(traceId, RagSseEventType.STATUS, 1,
                    java.util.Map.of("stage", "RETRIEVING")));
            conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                    ChatMessageStatus.FAILED, "not ready", 0, "{\"code\":\"RAG_DEPENDENCY_UNAVAILABLE\"}");
            sink.accept(eventFactory.create(traceId, RagSseEventType.ERROR, 2,
                    java.util.Map.of("code", "RAG_DEPENDENCY_UNAVAILABLE", "message", "not ready",
                            "retryable", true, "traceId", traceId)));
            return null;
        }).when(orchestration).run(any(), any(), any(), any(), any(), any(), any(), any());
        RagGenerationExecutionService generation = new RagGenerationExecutionService(admission,
                new RagStreamExecutionService(executor, scheduler,
                        new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1)));
        RagChatStreamService service = new RagChatStreamService(owners, conversations, generation, orchestration, factory,
                new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1),
                new TraceIdGenerator(Clock.systemUTC(), new java.security.SecureRandom()));
        service.open(new ChatStreamRequest("01K80000000000000000000031", "hello", null, null),
                new MockHttpServletRequest(), new MockHttpServletResponse());
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (!bridge.isClosed() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }

        assertThat(bridge.stream().snapshot()).extracting(event -> event.type())
                .containsExactly(RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.ERROR);
        verify(conversations).transitionAssistantMessage(any(), org.mockito.ArgumentMatchers.eq(ChatMessageStatus.PENDING),
                org.mockito.ArgumentMatchers.eq(ChatMessageStatus.STREAMING), any(), any(Integer.class), any());
        verify(conversations).transitionAssistantMessage(any(), org.mockito.ArgumentMatchers.eq(ChatMessageStatus.STREAMING),
                org.mockito.ArgumentMatchers.eq(ChatMessageStatus.FAILED), any(), any(Integer.class), any());
        verify(permit).close();
    }

    @Test
    void disconnectBeforeWorkerHandleIsPublishedStillCancelsWorker() {
        RagConversationOwnerResolver owners = mock(RagConversationOwnerResolver.class);
        RagConversationService conversations = mock(RagConversationService.class);
        RagGenerationExecutionService generation = mock(RagGenerationExecutionService.class);
        RagChatOrchestrationService orchestration = mock(RagChatOrchestrationService.class);
        RagSseEmitterFactory factory = mock(RagSseEmitterFactory.class);
        ConversationOwner owner = new ConversationOwner(42L, null);
        when(owners.resolve(any(), any())).thenReturn(owner);
        when(conversations.appendMessage(any(), any(), any(), any(), any(), any(), any(Integer.class), any()))
                .thenReturn(message("01K80000000000000000000045", ChatSenderType.USER,
                        ChatMessageStatus.COMPLETED));
        when(conversations.appendPendingAssistant(any(), any(), any()))
                .thenReturn(message("01K80000000000000000000046", ChatSenderType.ASSISTANT,
                        ChatMessageStatus.PENDING));
        SseEmitter transport = mock(SseEmitter.class);
        AtomicReference<Runnable> completion = new AtomicReference<>();
        doAnswer(invocation -> {
            completion.set(invocation.getArgument(0));
            return transport;
        }).when(transport).onCompletion(any());
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(transport);
        when(factory.open(any())).thenReturn(bridge);
        RagStreamExecutionService.StreamHandle handle = mock(RagStreamExecutionService.StreamHandle.class);
        when(generation.start(any(), any(), any())).thenAnswer(invocation -> {
            completion.get().run();
            return handle;
        });

        RagChatStreamService service = new RagChatStreamService(owners, conversations, generation, orchestration,
                factory, new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1),
                new TraceIdGenerator(Clock.systemUTC(), new java.security.SecureRandom()));

        service.open(new ChatStreamRequest("01K80000000000000000000031", "hello", null, null),
                new MockHttpServletRequest(), new MockHttpServletResponse());

        verify(handle).cancel();
    }

    @Test
    void replaysOnlyAnAuthorizedTraceWithoutAppendingToRedis() {
        RagConversationOwnerResolver owners = mock(RagConversationOwnerResolver.class);
        RagConversationService conversations = mock(RagConversationService.class);
        RagGenerationExecutionService generation = mock(RagGenerationExecutionService.class);
        RagChatOrchestrationService orchestration = mock(RagChatOrchestrationService.class);
        RagSseEmitterFactory factory = mock(RagSseEmitterFactory.class);
        RagSseReplayStore replay = mock(RagSseReplayStore.class);
        ConversationOwner owner = new ConversationOwner(42L, null);
        RagOwnedAssistantStream authorized = new RagOwnedAssistantStream(
                "01K80000000000000000000031", "01K80000000000000000000032",
                "01K80000000000000000000033", ChatMessageStatus.STREAMING);
        SseEmitter transport = mock(SseEmitter.class);
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(transport, replay);
        RagSseEvent accepted = new RagSseEvent("01K80000000000000000000034",
                RagSseEventType.ACCEPTED, 0, authorized.traceId(),
                java.util.Map.of("sessionId", authorized.sessionNo(), "messageId", authorized.messageNo()));
        when(conversations.findOwnedAssistantStream(authorized.traceId(), owner)).thenReturn(authorized);
        when(factory.open(any())).thenReturn(bridge);
        when(replay.replayAfter(authorized.traceId(), "01K80000000000000000000035"))
                .thenReturn(List.of(accepted));
        RagChatStreamService service = new RagChatStreamService(owners, conversations, generation, orchestration,
                factory, new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1),
                new TraceIdGenerator(Clock.systemUTC(), new java.security.SecureRandom()), replay, null,
                new RagSseProperties(Duration.ofMinutes(5), 200, Duration.ofSeconds(10)));

        assertThat(service.replay(authorized.traceId(), "01K80000000000000000000035", owner))
                .isSameAs(transport);
        verify(replay).replayAfter(authorized.traceId(), "01K80000000000000000000035");
        verify(replay, org.mockito.Mockito.never()).append(org.mockito.ArgumentMatchers.any());
        assertThat(bridge.isClosed()).isTrue();
    }

    private ChatMessage message(String messageNo, ChatSenderType sender, ChatMessageStatus status) {
        return new ChatMessage(1L, messageNo, 2L, 0, sender, 42L, "", status, null, 0, null,
                LocalDateTime.now());
    }
}
