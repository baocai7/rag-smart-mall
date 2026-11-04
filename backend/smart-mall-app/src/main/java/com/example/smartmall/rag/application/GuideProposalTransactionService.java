package com.example.smartmall.rag.application;

import com.example.smartmall.catalog.application.GuideCatalogConfirmationService;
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

/** Short owner-locked confirmation boundary. No model calls and no claim of a MySQL/Redis distributed transaction. */
@Service
public class GuideProposalTransactionService {
    private final RagConversationRepository sessions;
    private final GuideStateStore states;
    private final GuideProposalStore proposals;
    private final GuideCatalogConfirmationService catalog;
    private final GuideStateProperties properties;
    private final Clock clock;
    private final GuideTurnProjectionService projections;
    private final CurrentPrincipalProvider principals;
    public GuideProposalTransactionService(RagConversationRepository sessions, GuideStateStore states,
            GuideProposalStore proposals, GuideCatalogConfirmationService catalog, GuideStateProperties properties,
            Clock clock, GuideTurnProjectionService projections, CurrentPrincipalProvider principals) {
        this.sessions=sessions;this.states=states;this.proposals=proposals;this.catalog=catalog;this.properties=properties;this.clock=clock;
        this.projections=projections;this.principals=principals;
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public void check(String sessionNo,ConversationOwner owner,String revision) {
        readAuthorized(sessionNo,owner,revision);
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public GuideStateSnapshot snapshot(String sessionNo,ConversationOwner owner,String revision) {
        return readAuthorized(sessionNo,owner,revision);
    }
    private GuideStateSnapshot readAuthorized(String sessionNo,ConversationOwner owner,String revision) {
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        String no = parseSessionNo(sessionNo);
        if (owner.isGuest()) {
            return current(ownedSession(no,owner),owner,revision);
        }
        try {
            long actor = requireActor();
            if (owner.userId() == null || actor != owner.userId()) throw denied();
            var found = sessions.findOwnedActiveSessionForUpdate(no,owner,now());
            if (found.isEmpty()) throw sessionNotFound();
            var session = found.get();
            recheck(actor);
            projections.reconcile(session,owner);
            return current(session,owner,revision);
        } catch (DataAccessException | TransactionException exception) {
            throw snapshotUnavailable();
        }
    }
    private long requireActor() {
        return principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public GuideProposalStore.Issued issue(String sessionNo,ConversationOwner owner,String revision,
            GuideSlotMappingService.Result mapped) {
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        String no = parseSessionNo(sessionNo);
        if (owner.isGuest()) {
            return issueOwned(ownedSession(no,owner),owner,revision,mapped);
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) throw denied();
            var found = sessions.findOwnedActiveSessionForUpdate(no,owner,now());
            if (found.isEmpty()) {
                recheck(actor);
                throw sessionNotFound();
            }
            var session = found.get();
            recheck(actor);
            projections.reconcile(session,owner);
            GuideStateSnapshot state = current(session,owner,revision);
            GuideProposalStore.Issued issued = writeProposal(session,owner,state,mapped);
            recheck(actor);
            return issued;
        } catch (DataAccessException | TransactionException exception) {
            throw issueUnavailable();
        }
    }
    private GuideProposalStore.Issued issueOwned(ChatSession session,ConversationOwner owner,String revision,
            GuideSlotMappingService.Result mapped) {
        return writeProposal(session,owner,current(session,owner,revision),mapped);
    }
    private GuideProposalStore.Issued writeProposal(ChatSession session,ConversationOwner owner,GuideStateSnapshot state,
            GuideSlotMappingService.Result mapped) {
        if (!"REVIEW_REQUIRED".equals(mapped.outcome()) || !mapped.requiresConfirmation() || mapped.proposedSlots()==null) throw conflict();
        var slots=mapped.proposedSlots();var fingerprint=stamp(slots);
        if("EXPLICIT_SLOT_EDIT".equals(mapped.proposalSource()))return proposals.issueExplicit(session.id(),owner,state,slots,fingerprint,ttl(session));
        return proposals.issue(session.id(),owner,state,slots,fingerprint,mapped.promptVersionId(),mapped.promptVersion(),ttl(session));
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    public GuideStateSnapshot confirm(String sessionNo,ConversationOwner owner,String token,String revision,Boolean confirmed) {
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        if (!Boolean.TRUE.equals(confirmed)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Explicit confirmation is required.");
        if (!GuideProposal.uuid(token) || !GuideProposal.uuid(revision)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid proposal token or expectedRevision.");
        String no = parseSessionNo(sessionNo);
        if (owner.isGuest()) {
            return confirmOwned(ownedSession(no,owner),owner,token,revision);
        }
        try {
            long actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) throw denied();
            var found = sessions.findOwnedActiveSessionForUpdate(no,owner,now());
            if (found.isEmpty()) {
                recheck(actor);
                throw sessionNotFound();
            }
            var session = found.get();
            recheck(actor);
            projections.reconcile(session,owner);
            var proposal=proposals.read(session.id(),owner,token);
            if (!revision.equals(proposal.expectedRevision())) throw conflict();
            var state=states.read(session.id(),owner);
            if (proposal.appliedState()!=null) {
                if (!proposal.appliedState().equals(state)) throw conflict();
                recheck(actor);
                return state;
            }
            if (!revision.equals(state.revision())) throw conflict();
            if (!proposal.catalogFingerprint().equals(stamp(proposal.slots()))) throw conflict();
            recheck(actor);
            GuideStateSnapshot next = proposals.apply(session.id(),owner,proposal,state,ttl(session));
            recheck(actor);
            return next;
        } catch (DataAccessException | TransactionException exception) {
            throw confirmUnavailable();
        }
    }
    private GuideStateSnapshot confirmOwned(ChatSession session,ConversationOwner owner,String token,String revision) {
        var proposal=proposals.read(session.id(),owner,token);
        if (!revision.equals(proposal.expectedRevision())) throw conflict();
        var state=states.read(session.id(),owner);
        if (proposal.appliedState()!=null) {
            if (!proposal.appliedState().equals(state)) throw conflict();
            return state;
        }
        if (!revision.equals(state.revision())) throw conflict();
        if (!proposal.catalogFingerprint().equals(stamp(proposal.slots()))) throw conflict();
        return proposals.apply(session.id(),owner,proposal,state,ttl(session));
    }
    private String stamp(GuideSlots slots) {
        return catalog.fingerprint(slots.categoryId(),slots.specs(),slots.excludeBrands()).orElseThrow(this::conflict);
    }
    private GuideStateSnapshot current(ChatSession session,ConversationOwner owner,String revision) {
        if (revision!=null && !GuideProposal.uuid(revision)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid expectedRevision.");
        var state=states.read(session.id(),owner);
        if (!Objects.equals(state.revision(),revision)) throw conflict();
        return state;
    }
    private ChatSession owned(String value,ConversationOwner owner) {
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        return ownedSession(parseSessionNo(value),owner);
    }
    private ChatSession ownedSession(String no,ConversationOwner owner) {
        var session=sessions.findOwnedActiveSessionForUpdate(no,owner,now())
                .orElseThrow(this::sessionNotFound);
        projections.reconcile(session,owner);
        return session;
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
            if (!sessions.canManageOwnSession(actor)) throw denied();
            return actor;
        } catch (DataAccessException exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Assistant session permission is currently unavailable.");
        }
    }
    private void recheck(long actor) {
        if (authorize() != actor) throw denied();
    }
    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED,
                "Current customer assistant session permission is required.");
    }
    private ApiException sessionNotFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found.");
    }
    private ApiException confirmUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide proposal confirm is currently unavailable.");
    }
    private ApiException issueUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide proposal issue is currently unavailable.");
    }
    private ApiException snapshotUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide proposal snapshot is currently unavailable.");
    }
    private Duration ttl(ChatSession session) {
        if (session.expiresAt()==null) return properties.stateTtl();
        var remaining=Duration.between(clock.instant(),session.expiresAt().toInstant(ZoneOffset.UTC));
        if (remaining.toMillis()<1) throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found.");
        return remaining.compareTo(properties.stateTtl())<0?remaining:properties.stateTtl();
    }
    private ApiException conflict() { return new ApiException(ErrorCode.STATE_CONFLICT,"Guide proposal or catalog changed; create a new preview."); }
}
