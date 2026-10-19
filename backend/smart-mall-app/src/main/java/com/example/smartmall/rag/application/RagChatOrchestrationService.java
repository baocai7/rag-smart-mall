package com.example.smartmall.rag.application;

import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.rag.domain.ChatClient;
import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.EvidencePolicy;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.RagSseEventType;
import com.example.smartmall.rag.domain.RagPromptVersion;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** Executes the provider-neutral RAG-only path after HTTP admission. */
@Service
public class RagChatOrchestrationService {

    private static final int MAX_OUTPUT_TOKENS = 1_024;
    private static final double TEMPERATURE = 0.2d;

    private final RagIntentRouter router;
    private final RagKnowledgeRetrievalPort retrieval;
    private final RagPromptAssembler prompts;
    private final ChatClient chat;
    private final RagConversationService conversations;
    private final RagPromptVersionProvider promptVersions;

    public RagChatOrchestrationService(RagIntentRouter router,
            RagKnowledgeRetrievalPort retrieval, RagPromptAssembler prompts, ChatClient chat,
            RagConversationService conversations) {
        this(router, retrieval, prompts, chat, conversations, RagPromptVersion::fallback);
    }

    @Autowired
    public RagChatOrchestrationService(RagIntentRouter router,
            RagKnowledgeRetrievalPort retrieval, RagPromptAssembler prompts, ChatClient chat,
            RagConversationService conversations, RagPromptVersionProvider promptVersions) {
        this.router = router;
        this.retrieval = retrieval;
        this.prompts = prompts;
        this.chat = chat;
        this.conversations = conversations;
        this.promptVersions = promptVersions;
    }

    public void run(ChatStreamRequest request, ConversationOwner owner, String traceId,
            ChatMessage assistant, RagStreamExecutionService.CancellationToken token,
            Consumer<RagSseEvent> sink, RagSseEmitterBridge bridge, EventFactory events) {
        AtomicLong sequence = new AtomicLong(1);
        try {
            var route = router.route(request.message(), request.productId(), !owner.isGuest());
            if (!route.allowed()) {
                fail(assistant, ChatMessageStatus.COMPLETED, "Login is required for this assistant request.",
                        "RAG_AUTHENTICATION_REQUIRED", traceId, sequence.getAndIncrement(), sink, bridge, events, false);
                return;
            }
            sink.accept(events.create(traceId, RagSseEventType.STATUS, sequence.getAndIncrement(),
                    Map.of("stage", "RETRIEVING")));
            token.throwIfCancelled();

            RagKnowledgeRetrievalPort.RetrievalResult result = retrieval.retrieve(request.message(),
                    request.productId());
            sink.accept(events.create(traceId, RagSseEventType.RETRIEVAL, sequence.getAndIncrement(),
                    Map.of("count", result.candidateCount(), "durationMs", result.durationMs())));
            token.throwIfCancelled();

            RagKnowledgeRetrievalPort.Decision decision = result.decision();
            if (decision.type() != RagKnowledgeRetrievalPort.DecisionType.ALLOW) {
                sink.accept(events.create(traceId, RagSseEventType.STATUS, sequence.getAndIncrement(),
                        Map.of("stage", "DEGRADED")));
                String refusal = decision.type() == RagKnowledgeRetrievalPort.DecisionType.CLARIFY
                        ? "我找到了相关内容，但证据还不足以给出确定答案。请补充商品或问题范围。"
                        : "当前没有足够可靠的知识证据回答这个问题。";
                conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                        ChatMessageStatus.COMPLETED, refusal, 0,
                        "{\"code\":\"RAG_NO_EVIDENCE\"}");
                sink.accept(events.create(traceId, RagSseEventType.ERROR, sequence.getAndIncrement(), Map.of(
                        "code", "RAG_NO_EVIDENCE", "message", refusal, "retryable", false,
                        "traceId", traceId)));
                return;
            }

            sink.accept(events.create(traceId, RagSseEventType.STATUS, sequence.getAndIncrement(),
                    Map.of("stage", "GENERATING")));
            var promptEvidence = decision.selected().stream().map(this::toPromptCandidate).toList();
            var prompt = prompts.assemble(request.message(), promptEvidence, List.of(), request.constraints(),
                    promptVersions.activeShoppingRag());
            StringBuilder answer = new StringBuilder();
            chat.stream(new ChatClient.ChatRequest(
                    List.of(new ChatClient.Message("user", prompt.text())), MAX_OUTPUT_TOKENS, TEMPERATURE), delta -> {
                        token.throwIfCancelled();
                        if (!delta.text().isEmpty()) {
                            answer.append(delta.text());
                            long eventSequence = sequence.getAndIncrement();
                            sink.accept(events.create(traceId, RagSseEventType.TOKEN,
                                    eventSequence, Map.of("sequence", eventSequence, "text", delta.text())));
                        }
                    });
            token.throwIfCancelled();
            if (answer.isEmpty()) {
                throw new IllegalStateException("Chat provider returned an empty completion.");
            }
            conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                    ChatMessageStatus.COMPLETED, answer.toString(), 0, null);
            sink.accept(events.create(traceId, RagSseEventType.DONE, sequence.getAndIncrement(), Map.of(
                    "status", "COMPLETED", "messageId", assistant.messageNo(), "durationMs", 0,
                    "traceId", traceId)));
        } catch (CancellationException exception) {
            try {
                conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                        ChatMessageStatus.CANCELLED, "", 0, null);
            } catch (RuntimeException ignored) {
                // The transport may have won the terminal race.
            }
            throw exception;
        } catch (RuntimeException exception) {
            String code = exception.getClass().getSimpleName().contains("Quota")
                    ? "CHAT_PROVIDER_QUOTA_EXHAUSTED" : "RAG_DEPENDENCY_UNAVAILABLE";
            fail(assistant, ChatMessageStatus.FAILED, "Assistant dependencies are temporarily unavailable.",
                    code, traceId, sequence.getAndIncrement(), sink, bridge, events, true);
        }
    }

    private EvidencePolicy.Candidate toPromptCandidate(RagKnowledgeRetrievalPort.Candidate candidate) {
        return new EvidencePolicy.Candidate(candidate.sourceId(), candidate.versionId(), candidate.chunkId(),
                candidate.pageFrom(), candidate.pageTo(), candidate.contentHash(), candidate.quote(),
                candidate.score(), candidate.activeAndVerified());
    }

    private void fail(ChatMessage assistant, ChatMessageStatus status, String content, String code,
            String traceId, long sequence, Consumer<RagSseEvent> sink, RagSseEmitterBridge bridge,
            EventFactory events, boolean retryable) {
        conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                status, content, 0, "{\"code\":\"" + code + "\"}");
        if (!bridge.isClosed()) {
            sink.accept(events.create(traceId, RagSseEventType.ERROR, sequence, Map.of(
                    "code", code, "message", content, "retryable", retryable, "traceId", traceId)));
        }
    }

    @FunctionalInterface
    public interface EventFactory {
        RagSseEvent create(String traceId, RagSseEventType type, long sequence, Map<String, Object> data);
    }
}
