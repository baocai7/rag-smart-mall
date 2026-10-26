package com.example.smartmall.rag.domain;

import java.time.Duration;

public interface GuideStateStore {
    GuideStateSnapshot read(long sessionId, ConversationOwner owner);
    GuideStateSnapshot compareAndSet(long sessionId, ConversationOwner owner, String expectedRevision,
            GuideSlots slots, int round, Duration ttl);

    /** Replays only a durable SQL intent. Missing/changed state is superseded, never restored. */
    GuideTurnCommit.ProjectionStatus projectCommitted(long sessionId, ConversationOwner owner,
            String baseRevision, GuideStateSnapshot next, Duration remainingTtl);
}
