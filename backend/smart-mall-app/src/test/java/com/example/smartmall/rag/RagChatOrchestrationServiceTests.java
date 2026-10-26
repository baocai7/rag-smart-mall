package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.rag.application.RagChatOrchestrationService;
import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.rag.application.RagIntentRouter;
import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort;
import com.example.smartmall.rag.application.RagPromptAssembler;
import com.example.smartmall.rag.application.RagSseEmitterBridge;
import com.example.smartmall.rag.application.RagStreamExecutionService;
import com.example.smartmall.rag.application.RagAnswerCompletionService;
import com.example.smartmall.rag.domain.ChatClient;
import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatProviderQuotaExhaustedException;
import com.example.smartmall.rag.domain.ChatProviderUnavailableException;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagSseEventType;
import com.example.smartmall.rag.domain.RagPromptVersion;
import com.example.smartmall.rag.domain.TraceSnapshot;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class RagChatOrchestrationServiceTests {

    @Test
    void completesWithTokensAfterRetrievalAndEvidenceGate() {
        RagIntentRouter router = new RagIntentRouter();
        RagKnowledgeRetrievalPort retrieval = mock(RagKnowledgeRetrievalPort.class);
        RagPromptAssembler prompts = new RagPromptAssembler();
        ChatClient chat = mock(ChatClient.class);
        RagConversationService conversations = mock(RagConversationService.class);
        String content = "Seven days return policy";
        String hash = "0000000000000000000000000000000000000000000000000000000000000000";
        RagKnowledgeRetrievalPort.Candidate candidate = new RagKnowledgeRetrievalPort.Candidate(
                "1", "2", "3", 3, 3, hash, content, 0.91d, true, null, content,
                "Return policy", 2);
        when(retrieval.retrieve("return policy", null)).thenReturn(new RagKnowledgeRetrievalPort.RetrievalResult(
                1, 7, new RagKnowledgeRetrievalPort.Decision(
                        RagKnowledgeRetrievalPort.DecisionType.ALLOW, List.of(candidate), "matched")));
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            java.util.function.Consumer<ChatClient.ChatDelta> sink = invocation.getArgument(1);
            sink.accept(new ChatClient.ChatDelta("Seven days", false, "", ChatClient.Usage.empty()));
            sink.accept(new ChatClient.ChatDelta("", true, "stop", ChatClient.Usage.empty()));
            return null;
        }).when(chat).stream(any(), any());

        RagAnswerCompletionService completion = mock(RagAnswerCompletionService.class);
        RagChatOrchestrationService service = new RagChatOrchestrationService(router, retrieval, prompts, chat,
                conversations, () -> new RagPromptVersion(12L, RagPromptVersion.SHOPPING_RAG_TEMPLATE, 3,
                        "Approved active prompt."), completion, mock(com.example.smartmall.rag.application.GuideConversationOrchestrationService.class));
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(mock(SseEmitter.class));
        bridge.send(event("01K80000000000000000000031", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "01K80000000000000000000031", "messageId", "01K80000000000000000000032")));
        ChatMessage assistant = message("01K80000000000000000000032");
        var token = mock(RagStreamExecutionService.CancellationToken.class);

        service.run(new ChatStreamRequest("01K80000000000000000000031", "return policy", null, null),
                new ConversationOwner(42L, null), "01K80000000000000000000033", assistant, token,
                bridge::send, bridge, this::event);

        assertThat(bridge.stream().snapshot()).extracting(event -> event.type())
                .containsExactly(RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.RETRIEVAL,
                        RagSseEventType.STATUS, RagSseEventType.TOKEN, RagSseEventType.CITATION,
                        RagSseEventType.DONE);
        var request = org.mockito.ArgumentCaptor.forClass(ChatClient.ChatRequest.class);
        verify(chat).stream(request.capture(), any());
        assertThat(request.getValue().messages().getFirst().content()).contains("Approved active prompt.");
        var trace = org.mockito.ArgumentCaptor.forClass(TraceSnapshot.class);
        var citations = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(completion).complete(org.mockito.ArgumentMatchers.eq(assistant),
                org.mockito.ArgumentMatchers.eq(new ConversationOwner(42L, null)),
                org.mockito.ArgumentMatchers.eq("Seven days"), trace.capture(), anyList(), citations.capture(), any());
        assertThat(trace.getValue().promptVersionId()).isEqualTo(12L);
        assertThat(trace.getValue().status()).isEqualTo("COMPLETED");
        assertThat(citations.getValue()).hasSize(1);
    }

    @Test
    void returnsNoEvidenceWithoutCallingChat() {
        RagConversationService conversations = mock(RagConversationService.class);
        RagKnowledgeRetrievalPort retrieval = mock(RagKnowledgeRetrievalPort.class);
        ChatClient chat = mock(ChatClient.class);
        when(retrieval.retrieve("unknown", null)).thenReturn(new RagKnowledgeRetrievalPort.RetrievalResult(
                0, 2, new RagKnowledgeRetrievalPort.Decision(
                        RagKnowledgeRetrievalPort.DecisionType.REFUSED, List.of(), "No evidence")));
        RagChatOrchestrationService service = new RagChatOrchestrationService(new RagIntentRouter(), retrieval,
                new RagPromptAssembler(), chat, conversations, RagPromptVersion::fallback,
                mock(RagAnswerCompletionService.class),mock(com.example.smartmall.rag.application.GuideConversationOrchestrationService.class));
        RagSseEmitterBridge bridge = RagSseEmitterBridge.fromEmitter(mock(SseEmitter.class));
        bridge.send(event("01K80000000000000000000041", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "01K80000000000000000000041", "messageId", "01K80000000000000000000042")));
        ChatMessage assistant = message("01K80000000000000000000042");
        service.run(new ChatStreamRequest("01K80000000000000000000041", "unknown", null, null),
                new ConversationOwner(42L, null), "01K80000000000000000000043", assistant,
                mock(RagStreamExecutionService.CancellationToken.class), bridge::send, bridge, this::event);

        assertThat(bridge.stream().snapshot()).extracting(event -> event.type())
                .containsExactly(RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.RETRIEVAL,
                        RagSseEventType.STATUS, RagSseEventType.ERROR);
        org.mockito.Mockito.verifyNoInteractions(chat);
        verify(conversations).transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                ChatMessageStatus.COMPLETED, "当前没有足够可靠的知识证据回答这个问题。", 0,
                "{\"code\":\"RAG_NO_EVIDENCE\"}");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void emitsOrderedSanitizedTerminalErrorAfterPartialTokens(boolean quotaFailure) {
        StreamFixture fixture = allowedStream();
        doAnswer(invocation -> {
            java.util.function.Consumer<ChatClient.ChatDelta> sink = invocation.getArgument(1);
            sink.accept(new ChatClient.ChatDelta("Partial", false, "", ChatClient.Usage.empty()));
            sink.accept(new ChatClient.ChatDelta(" answer", false, "", ChatClient.Usage.empty()));
            if (quotaFailure) {
                throw new ChatProviderQuotaExhaustedException();
            }
            throw new ChatProviderUnavailableException("upstream-sensitive-response");
        }).when(fixture.chat()).stream(any(), any());

        fixture.run(mock(RagStreamExecutionService.CancellationToken.class));

        var events = fixture.bridge().stream().snapshot();
        assertThat(events).extracting(event -> event.type()).containsExactly(
                RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.RETRIEVAL,
                RagSseEventType.STATUS, RagSseEventType.TOKEN, RagSseEventType.TOKEN, RagSseEventType.ERROR);
        assertThat(events).extracting(event -> event.sequence()).containsExactly(0L, 1L, 2L, 3L, 4L, 5L, 6L);
        String code = quotaFailure ? "CHAT_PROVIDER_QUOTA_EXHAUSTED" : "RAG_DEPENDENCY_UNAVAILABLE";
        assertThat(events.getLast().data()).containsEntry("code", code).containsEntry("retryable", !quotaFailure);
        assertThat(events.toString()).doesNotContain("upstream-sensitive-response");
        assertThat(fixture.bridge().isClosed()).isTrue();
        verify(fixture.conversations()).transitionAssistantMessage(fixture.assistant().messageNo(),
                ChatMessageStatus.STREAMING, ChatMessageStatus.FAILED,
                "Assistant dependencies are temporarily unavailable.", 0, "{\"code\":\"" + code + "\"}");
    }

    @Test
    void rejectsEmptyProviderCompletionWithoutEmittingDone() {
        StreamFixture fixture = allowedStream();

        fixture.run(mock(RagStreamExecutionService.CancellationToken.class));

        assertThat(fixture.bridge().stream().snapshot()).extracting(event -> event.type()).containsExactly(
                RagSseEventType.ACCEPTED, RagSseEventType.STATUS, RagSseEventType.RETRIEVAL,
                RagSseEventType.STATUS, RagSseEventType.ERROR);
        assertThat(fixture.bridge().isClosed()).isTrue();
    }

    @Test
    void dailyCallLimitEmitsFixedTerminalErrorWithoutImmediateRetry() {
        StreamFixture fixture = allowedStream();
        org.mockito.Mockito.doThrow(new com.example.smartmall.shared.error.RateLimitException(3600))
                .when(fixture.chat()).stream(any(), any());
        fixture.run(mock(RagStreamExecutionService.CancellationToken.class));
        var terminal = fixture.bridge().stream().snapshot().getLast();
        assertThat(terminal.type()).isEqualTo(RagSseEventType.ERROR);
        assertThat(terminal.data()).containsEntry("code", "MODEL_DAILY_CALL_LIMIT")
                .containsEntry("retryable", false);
        assertThat(fixture.bridge().isClosed()).isTrue();
        verify(fixture.conversations()).transitionAssistantMessage(fixture.assistant().messageNo(),
                ChatMessageStatus.STREAMING, ChatMessageStatus.FAILED,
                "Today's model call limit has been reached. Please use ordinary search.", 0,
                "{\"code\":\"MODEL_DAILY_CALL_LIMIT\"}");
    }

    @Test
    void cancellationAtProviderReturnCannotCompletePartialAnswer() {
        StreamFixture fixture = allowedStream();
        var token = mock(RagStreamExecutionService.CancellationToken.class);
        var cancelled = new java.util.concurrent.atomic.AtomicBoolean();
        doAnswer(invocation -> {
            if (cancelled.get()) {
                throw new java.util.concurrent.CancellationException("cancelled");
            }
            return null;
        }).when(token).throwIfCancelled();
        doAnswer(invocation -> {
            java.util.function.Consumer<ChatClient.ChatDelta> sink = invocation.getArgument(1);
            sink.accept(new ChatClient.ChatDelta("Partial", false, "", ChatClient.Usage.empty()));
            cancelled.set(true);
            return null;
        }).when(fixture.chat()).stream(any(), any());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> fixture.run(token))
                .isInstanceOf(java.util.concurrent.CancellationException.class);

        verify(fixture.conversations()).transitionAssistantMessage(fixture.assistant().messageNo(),
                ChatMessageStatus.STREAMING, ChatMessageStatus.CANCELLED, "", 0, null);
        verify(fixture.completion(), never()).complete(any(), any(), any(), any(), anyList(), anyList(), any());
        assertThat(fixture.bridge().stream().snapshot()).extracting(event -> event.type())
                .doesNotContain(RagSseEventType.DONE, RagSseEventType.ERROR);
    }

    private StreamFixture allowedStream() {
        RagConversationService conversations = mock(RagConversationService.class);
        RagKnowledgeRetrievalPort retrieval = mock(RagKnowledgeRetrievalPort.class);
        ChatClient chat = mock(ChatClient.class);
        var candidate = new RagKnowledgeRetrievalPort.Candidate("1", "2", "3", 3, 3,
                "0".repeat(64), "Seven days return policy", 0.91d, true);
        when(retrieval.retrieve("return policy", null)).thenReturn(new RagKnowledgeRetrievalPort.RetrievalResult(
                1, 7, new RagKnowledgeRetrievalPort.Decision(
                        RagKnowledgeRetrievalPort.DecisionType.ALLOW, List.of(candidate), "matched")));
        var completion = mock(RagAnswerCompletionService.class);
        var service = new RagChatOrchestrationService(new RagIntentRouter(), retrieval,
                new RagPromptAssembler(), chat, conversations, RagPromptVersion::fallback, completion,mock(com.example.smartmall.rag.application.GuideConversationOrchestrationService.class));
        var bridge = RagSseEmitterBridge.fromEmitter(mock(SseEmitter.class));
        ChatMessage assistant = message("01K80000000000000000000032");
        bridge.send(event("01K80000000000000000000033", RagSseEventType.ACCEPTED, 0,
                Map.of("sessionId", "01K80000000000000000000031", "messageId", assistant.messageNo())));
        return new StreamFixture(service, chat, conversations, assistant, bridge, completion);
    }

    private record StreamFixture(RagChatOrchestrationService service, ChatClient chat,
            RagConversationService conversations, ChatMessage assistant, RagSseEmitterBridge bridge,
            RagAnswerCompletionService completion) {
        void run(RagStreamExecutionService.CancellationToken token) {
            service.run(new ChatStreamRequest("01K80000000000000000000031", "return policy", null, null),
                    new ConversationOwner(42L, null), "01K80000000000000000000033", assistant, token,
                    bridge::send, bridge, (trace, type, sequence, data) ->
                            new com.example.smartmall.rag.domain.RagSseEvent(
                                    String.format("01K80000000000000000000%03d", sequence + 50),
                                    type, sequence, trace, data));
        }
    }

    private ChatMessage message(String messageNo) {
        return new ChatMessage(1L, messageNo, 2L, 1, ChatSenderType.ASSISTANT, null, "", ChatMessageStatus.STREAMING,
                "01K80000000000000000000033", 0, null, LocalDateTime.now());
    }

    private com.example.smartmall.rag.domain.RagSseEvent event(String traceId, RagSseEventType type,
            long sequence, Map<String, Object> data) {
        return new com.example.smartmall.rag.domain.RagSseEvent(
                String.format("01K80000000000000000000%03d", sequence + 50), type, sequence, traceId, data);
    }
}
