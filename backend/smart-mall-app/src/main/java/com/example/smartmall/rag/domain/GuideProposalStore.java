package com.example.smartmall.rag.domain;

import java.time.Duration;

public interface GuideProposalStore {
    Issued issue(long sessionId, ConversationOwner owner, GuideStateSnapshot current, GuideSlots slots,
            String catalogFingerprint, long promptVersionId, int promptVersion, Duration stateTtl);
    Issued issueExplicit(long sessionId,ConversationOwner owner,GuideStateSnapshot current,GuideSlots slots,String catalogFingerprint,Duration stateTtl);
    GuideProposal read(long sessionId, ConversationOwner owner, String token);
    GuideStateSnapshot apply(long sessionId, ConversationOwner owner, GuideProposal proposal,
            GuideStateSnapshot current, Duration stateTtl);
    record Issued(GuideProposal proposal, long expiresInMillis) { }
}
