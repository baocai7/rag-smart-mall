package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.*;
import java.time.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Reconciles previously committed intents while the caller holds the current ownership row lock. */
@Service
public class GuideTurnProjectionService {
    private final GuideTurnCommitRepository commits;
    private final GuideStateStore states;
    private final Clock clock;
    public GuideTurnProjectionService(GuideTurnCommitRepository commits,GuideStateStore states,Clock clock) {
        this.commits=commits;this.states=states;this.clock=clock;
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void reconcile(ChatSession session,ConversationOwner owner) {
        for (var commit:commits.pending(session.id(),GuideTurnCommit.ownerHash(owner))) {
            var remaining=Duration.between(clock.instant(),commit.expiresAt().toInstant(ZoneOffset.UTC));
            var outcome=remaining.toMillis()<1 ? GuideTurnCommit.ProjectionStatus.SUPERSEDED
                    : states.projectCommitted(session.id(),owner,commit.baseRevision(),commit.snapshot(),remaining);
            commits.projected(commit.id(),outcome,LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC));
        }
    }
}
