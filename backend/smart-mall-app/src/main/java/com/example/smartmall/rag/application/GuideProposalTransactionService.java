package com.example.smartmall.rag.application;

import com.example.smartmall.catalog.application.GuideCatalogConfirmationService;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.*;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Service;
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
    public GuideProposalTransactionService(RagConversationRepository sessions, GuideStateStore states,
            GuideProposalStore proposals, GuideCatalogConfirmationService catalog, GuideStateProperties properties,
            Clock clock, GuideTurnProjectionService projections) {
        this.sessions=sessions;this.states=states;this.proposals=proposals;this.catalog=catalog;this.properties=properties;this.clock=clock;
        this.projections=projections;
    }
    @Transactional public void check(String sessionNo,ConversationOwner owner,String revision) {
        current(owned(sessionNo,owner),owner,revision);
    }
    @Transactional public GuideStateSnapshot snapshot(String sessionNo,ConversationOwner owner,String revision) {
        return current(owned(sessionNo,owner),owner,revision);
    }
    @Transactional public GuideProposalStore.Issued issue(String sessionNo,ConversationOwner owner,String revision,
            GuideSlotMappingService.Result mapped) {
        var session=owned(sessionNo,owner);var state=current(session,owner,revision);
        if (!"REVIEW_REQUIRED".equals(mapped.outcome()) || !mapped.requiresConfirmation() || mapped.proposedSlots()==null) throw conflict();
        var slots=mapped.proposedSlots();var fingerprint=stamp(slots);
        if("EXPLICIT_SLOT_EDIT".equals(mapped.proposalSource()))return proposals.issueExplicit(session.id(),owner,state,slots,fingerprint,ttl(session));
        return proposals.issue(session.id(),owner,state,slots,fingerprint,mapped.promptVersionId(),mapped.promptVersion(),ttl(session));
    }
    @Transactional public GuideStateSnapshot confirm(String sessionNo,ConversationOwner owner,String token,String revision,Boolean confirmed) {
        if (!Boolean.TRUE.equals(confirmed)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Explicit confirmation is required.");
        if (!GuideProposal.uuid(token) || !GuideProposal.uuid(revision)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid proposal token or expectedRevision.");
        var session=owned(sessionNo,owner);var proposal=proposals.read(session.id(),owner,token);
        if (!revision.equals(proposal.expectedRevision())) throw conflict();
        var state=states.read(session.id(),owner);
        if (proposal.appliedState()!=null) {
            // A lost-response retry can return the same applied state, but cannot resurrect it after reset/edit/expiry.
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
        if (remaining.toMillis()<1) throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found.");
        return remaining.compareTo(properties.stateTtl())<0?remaining:properties.stateTtl();
    }
    private ApiException conflict() { return new ApiException(ErrorCode.STATE_CONFLICT,"Guide proposal or catalog changed; create a new preview."); }
}
