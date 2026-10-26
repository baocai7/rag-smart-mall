package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.*;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Commits the answer, trace, hits and citations together, before any citation/DONE transport event. */
@Service
public class RagAnswerCompletionService {
    private final RagConversationRepository repository;
    private final RagConversationService conversations;
    private final RagTracePersistenceService traces;
    private final Clock clock;

    public RagAnswerCompletionService(RagConversationRepository repository, RagConversationService conversations,
            RagTracePersistenceService traces, Clock clock) {
        this.repository = repository;
        this.conversations = conversations;
        this.traces = traces;
        this.clock = clock;
    }

    @Transactional
    public void complete(ChatMessage assistant, ConversationOwner owner, String answer, TraceSnapshot trace,
            List<RagRetrievalCandidate> candidates, List<CitationSnapshot> citations, Runnable checkCancelled) {
        completeLocked(assistant,owner,answer,trace,candidates,citations,checkCancelled,()->{},null);
    }

    @Transactional
    public void completeFenced(ChatMessage assistant, ConversationOwner owner, String answer, TraceSnapshot trace,
            List<RagRetrievalCandidate> candidates, List<CitationSnapshot> citations, Runnable checkCancelled,Runnable checkGuide) {
        completeLocked(assistant,owner,answer,trace,candidates,citations,checkCancelled,Objects.requireNonNull(checkGuide),null);
    }

    @Transactional
    public void completeGuidePlan(ChatMessage assistant,ConversationOwner owner,String answer,TraceSnapshot trace,
            String metadata,Runnable checkCancelled,Runnable checkGuide) {
        completeLocked(assistant,owner,answer,trace,List.of(),List.of(),checkCancelled,Objects.requireNonNull(checkGuide),metadata);
    }

    @Transactional
    public void completeGuidePlanWithEvidence(ChatMessage assistant,ConversationOwner owner,String answer,TraceSnapshot trace,
            List<RagRetrievalCandidate> candidates,List<CitationSnapshot> citations,String metadata,Runnable checkCancelled,Runnable checkGuide) {
        completeLocked(assistant,owner,answer,trace,candidates,citations,checkCancelled,Objects.requireNonNull(checkGuide),metadata);
    }

    private void completeLocked(ChatMessage assistant, ConversationOwner owner, String answer, TraceSnapshot trace,
            List<RagRetrievalCandidate> candidates, List<CitationSnapshot> citations, Runnable checkCancelled,Runnable checkGuide,String metadata) {
        if (assistant == null || owner == null || trace == null || checkCancelled == null
                || assistant.senderType() != ChatSenderType.ASSISTANT
                || !Objects.equals(trace.assistantMessageId(), assistant.id())
                || !Objects.equals(trace.sessionId(), assistant.sessionId())
                || !Objects.equals(trace.userId(), owner.userId())
                || !Objects.equals(trace.traceId(), assistant.traceId()) || !"COMPLETED".equals(trace.status())) {
            throw new IllegalArgumentException("Answer completion facts do not match the assistant message.");
        }
        checkCancelled.run();
        // Use the same session-first lock as append, feedback, ownership claim and deletion.
        var session = repository.findOwnedActiveSessionForUpdate(assistant.sessionId(), owner,
                LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
        if (session.isEmpty()) throw new CancellationException("Conversation is no longer active for this owner.");
        checkCancelled.run();
        // Current ownership/state is fenced before the status changes, while reset/claim writers are excluded.
        checkGuide.run();
        conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                ChatMessageStatus.COMPLETED, answer, trace.outputTokens(), metadata);
        traces.persist(trace, candidates, citations);
        checkCancelled.run();
    }
}
