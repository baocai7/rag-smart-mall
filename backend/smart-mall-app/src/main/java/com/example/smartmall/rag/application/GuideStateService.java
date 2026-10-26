package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.*;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Holds the current session ownership row lock only across a short Redis operation, never a provider call. */
@Service
public class GuideStateService {
    private final RagConversationRepository sessions;
    private final GuideStateStore store;
    private final GuideStateProperties properties;
    private final Clock clock;
    private final GuideTurnProjectionService projections;
    public GuideStateService(RagConversationRepository sessions, GuideStateStore store, GuideStateProperties properties,
            Clock clock, GuideTurnProjectionService projections) {
        this.sessions=sessions;this.store=store;this.properties=properties;this.clock=clock;this.projections=projections;
    }
    @Transactional
    public GuideStateSnapshot read(String sessionNo, ConversationOwner owner) {
        return store.read(owned(sessionNo,owner).id(),owner);
    }
    @Transactional
    public GuideStateSnapshot replaceSlots(String sessionNo, ConversationOwner owner, String expectedRevision, GuideSlots slots) {
        if (slots==null) throw new ApiException(ErrorCode.VALIDATION_FAILED,"guideSlots is required.");
        var session=owned(sessionNo,owner);var current=current(session,owner,expectedRevision);
        return store.compareAndSet(session.id(),owner,expectedRevision,slots,current.guideRound(),ttl(session));
    }
    @Transactional
    public GuideStateSnapshot reset(String sessionNo, ConversationOwner owner, String expectedRevision) {
        var session=owned(sessionNo,owner);current(session,owner,expectedRevision);
        // A new empty revision is a fence; do not delete the key and let old work recreate the previous state.
        return store.compareAndSet(session.id(),owner,expectedRevision,GuideSlots.empty(),0,ttl(session));
    }
    /** Legacy state-only advance. Message admission must use GuideTurnCommitService instead. */
    @Transactional
    public GuideStateSnapshot advance(String sessionNo, ConversationOwner owner, String expectedRevision, GuideSlots slots) {
        if (slots==null) throw new ApiException(ErrorCode.VALIDATION_FAILED,"guideSlots is required.");
        var session=owned(sessionNo,owner);var current=current(session,owner,expectedRevision);
        if (current.guideRound()>=properties.maxRounds()) throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide round limit reached; reset is required.");
        return store.compareAndSet(session.id(),owner,expectedRevision,slots,current.guideRound()+1,ttl(session));
    }
    private GuideStateSnapshot current(ChatSession session, ConversationOwner owner, String revision) {
        if (revision!=null && !revision.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid expectedRevision.");
        }
        var current=store.read(session.id(),owner);
        if (!Objects.equals(current.revision(),revision)) throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide state changed; read the current revision.");
        return current;
    }
    private ChatSession owned(String value, ConversationOwner owner) {
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        String no=value==null?"":value.strip().toUpperCase(Locale.ROOT);
        if (!no.matches("[0-9A-HJKMNP-TV-Z]{26}")) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid sessionId.");
        var session=sessions.findOwnedActiveSessionForUpdate(no,owner,LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC))
                .orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found."));
        projections.reconcile(session,owner);
        return session;
    }
    private Duration ttl(ChatSession session) {
        if (session.expiresAt()==null) return properties.stateTtl();
        var remaining=Duration.between(clock.instant(),session.expiresAt().toInstant(ZoneOffset.UTC));
        if (remaining.toMillis()<=0) throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found.");
        return remaining.compareTo(properties.stateTtl())<0?remaining:properties.stateTtl();
    }
}
