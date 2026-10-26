package com.example.smartmall.rag.application;

import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.rag.domain.ChatClient;
import com.example.smartmall.rag.domain.ChatProviderQuotaExhaustedException;
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.CitationSnapshot;
import com.example.smartmall.rag.domain.EvidencePolicy;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.RagSseEventType;
import com.example.smartmall.rag.domain.RagPromptVersion;
import com.example.smartmall.rag.domain.RagRetrievalCandidate;
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
import com.example.smartmall.rag.domain.TraceSnapshot;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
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
    private final RagAnswerCompletionService completion;
    private final GuideConversationOrchestrationService guide;

    public RagChatOrchestrationService(RagIntentRouter router,
            RagKnowledgeRetrievalPort retrieval, RagPromptAssembler prompts, ChatClient chat,
            RagConversationService conversations, RagPromptVersionProvider promptVersions,
            RagAnswerCompletionService completion,GuideConversationOrchestrationService guide) {
        this.router = router;
        this.retrieval = retrieval;
        this.prompts = prompts;
        this.chat = chat;
        this.conversations = conversations;
        this.promptVersions = java.util.Objects.requireNonNull(promptVersions, "promptVersions");
        this.completion = java.util.Objects.requireNonNull(completion, "completion");
        this.guide = java.util.Objects.requireNonNull(guide,"guide");
    }

    public void run(ChatStreamRequest request, ConversationOwner owner, String traceId,
            ChatMessage assistant, RagStreamExecutionService.CancellationToken token,
            Consumer<RagSseEvent> sink, RagSseEmitterBridge bridge, EventFactory events) {
        run(request,owner,traceId,assistant,token,sink,bridge,events,()->{});
    }
    public void run(ChatStreamRequest request, ConversationOwner owner, String traceId,
            ChatMessage assistant, RagStreamExecutionService.CancellationToken token,
            Consumer<RagSseEvent> sink, RagSseEmitterBridge bridge, EventFactory events,Runnable checkGeneration) {
        RagStreamTiming timing = new RagStreamTiming();
        AtomicLong sequence = new AtomicLong(1);
        try {
            var route = router.route(request.message(), request.productId(), !owner.isGuest());
            if(request.guideTurn()!=null && router.plansGuide(request.message(),route)) {
                guide.run(request,owner,traceId,assistant,token,sink,bridge,events,checkGeneration);return;
            }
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
            RagPromptVersion promptVersion = promptVersions.activeShoppingRag();
            var prompt = prompts.assemble(request.message(), promptEvidence, List.of(), request.constraints(),
                    promptVersion);
            StringBuilder answer = new StringBuilder();
            timing.startGeneration();
            checkGeneration.run();
            chat.stream(new ChatClient.ChatRequest(
                    List.of(new ChatClient.Message("user", prompt.text())), MAX_OUTPUT_TOKENS, TEMPERATURE), delta -> {
                        token.throwIfCancelled();
                        if (!delta.text().isEmpty()) {
                            timing.recordFirstToken();
                            answer.append(delta.text());
                            long eventSequence = sequence.getAndIncrement();
                            sink.accept(events.create(traceId, RagSseEventType.TOKEN,
                                    eventSequence, Map.of("sequence", eventSequence, "text", delta.text())));
                        }
                    });
            timing.finishGeneration();
            token.throwIfCancelled();
            if (answer.isEmpty()) {
                throw new IllegalStateException("Chat provider returned an empty completion.");
            }
            List<CitationSnapshot> citations = citations(decision.selected());
            completeAnswer(request, owner, traceId, assistant, route, result, decision, promptVersion, citations,
                    answer.toString(), timing, token::throwIfCancelled,checkGeneration);
            for (CitationSnapshot citation : citations) {
                Map<String, Object> citationData = new LinkedHashMap<>();
                citationData.put("index", citation.ordinal());
                citationData.put("sourceId", Long.toUnsignedString(citation.sourceId()));
                citationData.put("sourceTitle", citation.sourceTitleSnapshot());
                citationData.put("quote", citation.quoteSnapshot());
                if (citation.knowledgeVersionId() != null) {
                    citationData.put("versionId", Long.toUnsignedString(citation.knowledgeVersionId()));
                }
                if (citation.sourceVersionSnapshot() != null) {
                    citationData.put("sourceVersion", citation.sourceVersionSnapshot());
                }
                if (citation.chunkId() != null) {
                    citationData.put("chunkId", Long.toUnsignedString(citation.chunkId()));
                }
                if (citation.pageNo() != null) {
                    citationData.put("pageNo", citation.pageNo());
                }
                if (citation.productId() != null) {
                    citationData.put("productId", Long.toUnsignedString(citation.productId()));
                }
                sink.accept(events.create(traceId, RagSseEventType.CITATION, sequence.getAndIncrement(), citationData));
            }
            sink.accept(events.create(traceId, RagSseEventType.DONE, sequence.getAndIncrement(), Map.of(
                    "status", "COMPLETED", "messageId", assistant.messageNo(), "durationMs", timing.totalMs(),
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
            boolean dailyLimited = exception instanceof com.example.smartmall.shared.error.RateLimitException;
            boolean chatQuota = exception instanceof ChatProviderQuotaExhaustedException;
            boolean embeddingQuota = exception instanceof EmbeddingQuotaExhaustedException;
            String code = dailyLimited ? "MODEL_DAILY_CALL_LIMIT"
                    : chatQuota ? "CHAT_PROVIDER_QUOTA_EXHAUSTED"
                    : embeddingQuota ? "EMBEDDING_PROVIDER_QUOTA_EXHAUSTED" : "RAG_DEPENDENCY_UNAVAILABLE";
            fail(assistant, ChatMessageStatus.FAILED, dailyLimited
                            ? "Today's model call limit has been reached. Please use ordinary search."
                            : "Assistant dependencies are temporarily unavailable.",
                    code, traceId, sequence.getAndIncrement(), sink, bridge, events,
                    !dailyLimited && !chatQuota && !embeddingQuota);
        }
    }

    private EvidencePolicy.Candidate toPromptCandidate(RagKnowledgeRetrievalPort.Candidate candidate) {
        return new EvidencePolicy.Candidate(candidate.sourceId(), candidate.versionId(), candidate.chunkId(),
                candidate.pageFrom(), candidate.pageTo(), candidate.contentHash(), candidate.quote(),
                candidate.score(), candidate.activeAndVerified());
    }

    private void completeAnswer(ChatStreamRequest request, ConversationOwner owner, String traceId,
            ChatMessage assistant, com.example.smartmall.rag.domain.RagRouteDecision route,
            RagKnowledgeRetrievalPort.RetrievalResult result,
            RagKnowledgeRetrievalPort.Decision decision, RagPromptVersion promptVersion,
            List<CitationSnapshot> citations, String answer, RagStreamTiming timing, Runnable checkCancelled,Runnable checkGeneration) {
        List<RagRetrievalCandidate> candidates = new java.util.ArrayList<>();
        int rank = 1;
        for (RagKnowledgeRetrievalPort.Candidate candidate : decision.selected()) {
            RetrievalHitSnapshot hit = new RetrievalHitSnapshot("RRF", rank++, parseId(candidate.chunkId()),
                    parseId(candidate.sourceId()), parseId(candidate.versionId()), parseId(candidate.productId()),
                    candidate.score(), true, candidate.pageFrom(), candidate.contentHash(),
                    "{\"channel\":\"hybrid\"}");
            candidates.add(new RagRetrievalCandidate(hit,
                    candidate.content() == null ? candidate.quote() : candidate.content(), candidate.sourceTitle(),
                    candidate.sourceVersion()));
        }
        var trace=new TraceSnapshot(traceId, request.message(), assistant.sessionId(),
                owner.userId(), null, assistant.id(), route.intent().name(), "COMPLETED", null, null,
                promptVersion.id(), "knowledge_active", decision.selected().size(), decision.selected().size(), 0,
                boundedMillis(result.durationMs()), 0, timing.firstTokenMs(), timing.generationMs(), timing.totalMs(), 0, 0,
                null, null, null);
        if (request.guideTurn()==null) completion.complete(assistant,owner,answer,trace,candidates,citations,checkCancelled);
        else completion.completeFenced(assistant,owner,answer,trace,candidates,citations,checkCancelled,checkGeneration);
    }

    private List<CitationSnapshot> citations(List<RagKnowledgeRetrievalPort.Candidate> selected) {
        List<CitationSnapshot> result = new java.util.ArrayList<>();
        int ordinal = 1;
        for (RagKnowledgeRetrievalPort.Candidate candidate : selected) {
            Long sourceId = parseId(candidate.sourceId());
            Long versionId = parseId(candidate.versionId());
            Long chunkId = parseId(candidate.chunkId());
            Long productId = parseId(candidate.productId());
            if (sourceId == null || versionId == null || chunkId == null || candidate.sourceTitle() == null
                    || candidate.sourceTitle().isBlank() || candidate.sourceVersion() == null
                    || candidate.quote() == null || candidate.quote().isBlank()) {
                throw new IllegalStateException("Selected knowledge evidence is missing citation metadata.");
            }
            result.add(new CitationSnapshot(sourceId, versionId, chunkId, productId, ordinal++, candidate.pageFrom(),
                    candidate.sourceTitle(), candidate.sourceVersion(), candidate.quote()));
        }
        return List.copyOf(result);
    }

    private Long parseId(String value) {
        try {
            long parsed = Long.parseUnsignedLong(value == null ? "" : value);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private Integer parseVersion(String value) {
        Long parsed = parseId(value);
        return parsed == null || parsed > Integer.MAX_VALUE ? null : parsed.intValue();
    }

    private int boundedMillis(long value) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, value));
    }

    private void fail(ChatMessage assistant, ChatMessageStatus status, String content, String code,
            String traceId, long sequence, Consumer<RagSseEvent> sink, RagSseEmitterBridge bridge,
            EventFactory events, boolean retryable) {
        conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                status, content, 0, "{\"code\":\"" + code + "\"}");
        if (!bridge.isClosed()) {
            sink.accept(events.create(traceId, RagSseEventType.ERROR, sequence, Map.of(
                    "code", code, "message", content, "retryable", retryable, "traceId", traceId)));
        } else {
            bridge.complete();
        }
    }

    @FunctionalInterface
    public interface EventFactory {
        RagSseEvent create(String traceId, RagSseEventType type, long sequence, Map<String, Object> data);
    }
}
