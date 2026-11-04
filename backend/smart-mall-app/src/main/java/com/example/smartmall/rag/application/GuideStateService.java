package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.*;
import java.util.Locale;
import java.util.Objects;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Holds the current session ownership row lock only across a short Redis operation, never a provider call. */
@Service
public class GuideStateService {
    private final RagConversationRepository sessions;
    private final GuideStateStore store;
    private final GuideStateProperties properties;
    private final Clock clock;
    private final GuideTurnProjectionService projections;
    private final CurrentPrincipalProvider principals;
    public GuideStateService(RagConversationRepository sessions, GuideStateStore store, GuideStateProperties properties,
            Clock clock, GuideTurnProjectionService projections, CurrentPrincipalProvider principals) {
        this.sessions=sessions;this.store=store;this.properties=properties;this.clock=clock;this.projections=projections;
        this.principals=principals;
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public GuideStateSnapshot read(String sessionNo, ConversationOwner owner) {
        requireOwner(owner);
        String no = parseSessionNo(sessionNo);
        if (owner.isGuest()) {
            return store.read(ownedSession(no, owner).id(), owner);
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            var found = sessions.findOwnedActiveSessionForUpdate(no, owner, now());
            if (found.isEmpty()) {
                recheck(actor);
                throw sessionNotFound();
            }
            var session = found.get();
            recheck(actor);
            projections.reconcile(session, owner);
            GuideStateSnapshot snapshot = store.read(session.id(), owner);
            recheck(actor);
            return snapshot;
        } catch (DataAccessException | TransactionException exception) {
            throw guideStateUnavailable();
        }
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public GuideStateSnapshot replaceSlots(String sessionNo, ConversationOwner owner, String expectedRevision, GuideSlots slots) {
        requireOwner(owner);
        if (slots==null) throw new ApiException(ErrorCode.VALIDATION_FAILED,"guideSlots is required.");
        String no = parseSessionNo(sessionNo);
        if (owner.isGuest()) {
            var session=ownedSession(no,owner);
            var current=current(session,owner,expectedRevision);
            return store.compareAndSet(session.id(),owner,expectedRevision,slots,current.guideRound(),ttl(session));
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            var found = sessions.findOwnedActiveSessionForUpdate(no, owner, now());
            if (found.isEmpty()) {
                recheck(actor);
                throw sessionNotFound();
            }
            var session = found.get();
            recheck(actor);
            projections.reconcile(session, owner);
            var current = current(session, owner, expectedRevision);
            GuideStateSnapshot next = store.compareAndSet(
                    session.id(), owner, expectedRevision, slots, current.guideRound(), ttl(session));
            recheck(actor);
            return next;
        } catch (DataAccessException | TransactionException exception) {
            throw guideStateReplaceUnavailable();
        }
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public GuideStateSnapshot reset(String sessionNo, ConversationOwner owner, String expectedRevision) {
        requireOwner(owner);
        String no = parseSessionNo(sessionNo);
        if (owner.isGuest()) {
            var session=ownedSession(no,owner);
            current(session,owner,expectedRevision);
            return store.compareAndSet(session.id(),owner,expectedRevision,GuideSlots.empty(),0,ttl(session));
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            var found = sessions.findOwnedActiveSessionForUpdate(no, owner, now());
            if (found.isEmpty()) {
                recheck(actor);
                throw sessionNotFound();
            }
            var session = found.get();
            recheck(actor);
            projections.reconcile(session, owner);
            current(session, owner, expectedRevision);
            GuideStateSnapshot next = store.compareAndSet(
                    session.id(), owner, expectedRevision, GuideSlots.empty(), 0, ttl(session));
            recheck(actor);
            return next;
        } catch (DataAccessException | TransactionException exception) {
            throw guideStateResetUnavailable();
        }
    }
    /** Legacy state-only advance. Message admission must use GuideTurnCommitService instead. */
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public GuideStateSnapshot advance(String sessionNo, ConversationOwner owner, String expectedRevision, GuideSlots slots) {
        requireOwner(owner);
        if (slots==null) throw new ApiException(ErrorCode.VALIDATION_FAILED,"guideSlots is required.");
        String no = parseSessionNo(sessionNo);
        if (owner.isGuest()) {
            var session=ownedSession(no,owner);
            var current=current(session,owner,expectedRevision);
            if (current.guideRound()>=properties.maxRounds()) throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide round limit reached; reset is required.");
            return store.compareAndSet(session.id(),owner,expectedRevision,slots,current.guideRound()+1,ttl(session));
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) {
                throw denied();
            }
            var found = sessions.findOwnedActiveSessionForUpdate(no, owner, now());
            if (found.isEmpty()) {
                recheck(actor);
                throw sessionNotFound();
            }
            var session = found.get();
            recheck(actor);
            projections.reconcile(session, owner);
            var current = current(session, owner, expectedRevision);
            if (current.guideRound()>=properties.maxRounds()) throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide round limit reached; reset is required.");
            GuideStateSnapshot next = store.compareAndSet(
                    session.id(), owner, expectedRevision, slots, current.guideRound()+1, ttl(session));
            recheck(actor);
            return next;
        } catch (DataAccessException | TransactionException exception) {
            throw guideStateAdvanceUnavailable();
        }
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
        requireOwner(owner);
        return ownedSession(parseSessionNo(value), owner);
    }
    private ChatSession ownedSession(String no, ConversationOwner owner) {
        var session=sessions.findOwnedActiveSessionForUpdate(no,owner,now())
                .orElseThrow(this::sessionNotFound);
        projections.reconcile(session,owner);
        return session;
    }
    private void requireOwner(ConversationOwner owner) {
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
    }
    private String parseSessionNo(String value) {
        String no=value==null?"":value.strip().toUpperCase(Locale.ROOT);
        if (!no.matches("[0-9A-HJKMNP-TV-Z]{26}")) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid sessionId.");
        return no;
    }
    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);
    }
    private long authorize() {
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!sessions.canManageOwnSession(actor)) {
                throw denied();
            }
            return actor;
        } catch (DataAccessException exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Assistant session permission is currently unavailable.");
        }
    }
    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }
    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED,
                "Current customer assistant session permission is required.");
    }
    private ApiException sessionNotFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found.");
    }
    private ApiException guideStateUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide state is currently unavailable.");
    }
    private ApiException guideStateReplaceUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide state replace is currently unavailable.");
    }
    private ApiException guideStateResetUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide state reset is currently unavailable.");
    }
    private ApiException guideStateAdvanceUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide state advance is currently unavailable.");
    }
    private Duration ttl(ChatSession session) {
        if (session.expiresAt()==null) return properties.stateTtl();
        var remaining=Duration.between(clock.instant(),session.expiresAt().toInstant(ZoneOffset.UTC));
        if (remaining.toMillis()<=0) throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found.");
        return remaining.compareTo(properties.stateTtl())<0?remaining:properties.stateTtl();
    }
}
