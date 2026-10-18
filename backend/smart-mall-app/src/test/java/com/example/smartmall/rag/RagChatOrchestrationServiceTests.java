package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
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
import com.example.smartmall.rag.domain.ChatClient;
import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagSseEventType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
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
                "1", "2", "3", 3, 3, hash, content, 0.91d, true);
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

        RagChatOrchestrationService service = new RagChatOrchestrationService(router, retrieval, prompts, chat,
                conversations);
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
                        RagSseEventType.STATUS, RagSseEventType.TOKEN, RagSseEventType.DONE);
        verify(conversations).transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                ChatMessageStatus.COMPLETED, "Seven days", 0, null);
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
                new RagPromptAssembler(), chat, conversations);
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
