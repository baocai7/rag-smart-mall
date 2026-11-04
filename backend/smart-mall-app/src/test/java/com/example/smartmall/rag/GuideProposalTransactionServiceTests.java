package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.GuideCatalogConfirmationService;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GuideProposalTransactionServiceTests {
    static final String NO="01M5N000000000000000000000",REV="00000000-0000-0000-0000-000000000001",TOKEN="00000000-0000-0000-0000-000000000002",NEXT="00000000-0000-0000-0000-000000000003",STAMP="a".repeat(64);
    final RagConversationRepository sessions=mock(RagConversationRepository.class);
    final GuideStateStore states=mock(GuideStateStore.class);
    final GuideProposalStore proposals=mock(GuideProposalStore.class);
    final GuideCatalogConfirmationService catalog=mock(GuideCatalogConfirmationService.class);
    final ConversationOwner owner=new ConversationOwner(7L,null);
    final Clock clock=Clock.fixed(Instant.parse("2026-10-24T00:00:00Z"),ZoneOffset.UTC);
    final GuideTurnProjectionService projections=mock(GuideTurnProjectionService.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final GuideProposalTransactionService service=new GuideProposalTransactionService(sessions,states,proposals,catalog,new GuideStateProperties(null,null),clock,projections,principals);
    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(sessions.canManageOwnSession(7)).thenReturn(true);
    }
    final GuideSlots slots=new GuideSlots("7",null,null,null,Map.of(),List.of(),false);
    final GuideStateSnapshot current=new GuideStateSnapshot(REV,3,GuideSlots.empty(),true);
    GuideProposal proposal(GuideStateSnapshot applied) { return new GuideProposal(TOKEN,REV,slots,STAMP,8,1,applied); }
    void owned() {
        when(sessions.findOwnedActiveSessionForUpdate(eq(NO),eq(owner),any())).thenReturn(Optional.of(new ChatSession(1,NO,7L,null,"synthetic","ACTIVE",null,LocalDateTime.ofInstant(clock.instant().plusSeconds(5),ZoneOffset.UTC),0,null,null)));
        when(states.read(1,owner)).thenReturn(current);when(proposals.read(1,owner,TOKEN)).thenReturn(proposal(null));
        when(catalog.fingerprint("7",Map.of(),List.of())).thenReturn(Optional.of(STAMP));
    }
    void code(Runnable work,ErrorCode code) { assertThatThrownBy(work::run).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(code)); }
    @Test void foreignOrInvalidSessionCannotReadProposalsOrState() {
        code(()->service.check(NO,null,null),ErrorCode.UNAUTHORIZED);code(()->service.check("bad",owner,null),ErrorCode.VALIDATION_FAILED);
        code(()->service.check(NO,owner,null),ErrorCode.RESOURCE_NOT_FOUND);verifyNoInteractions(states,proposals,catalog);
    }
    @Test void confirmationMustBeExplicitAndBoundToExactRevision() {
        code(()->service.confirm(NO,owner,TOKEN,REV,false),ErrorCode.VALIDATION_FAILED);verifyNoInteractions(sessions);
        owned();code(()->service.confirm(NO,owner,TOKEN,NEXT,true),ErrorCode.STATE_CONFLICT);
        verify(proposals,never()).apply(anyLong(),any(),any(),any(),any());
    }
    @Test void validConfirmationUsesServerSlotsAndSessionCappedTtlWithoutAdvancingRound() {
        owned();service.confirm(NO,owner,TOKEN,REV,true);
        verify(proposals).apply(1,owner,proposal(null),current,Duration.ofSeconds(5));assertThat(current.guideRound()).isEqualTo(3);
    }
    @Test void directoryChangeOrStaleStateRejectsBeforeRedisMutation() {
        owned();when(catalog.fingerprint("7",Map.of(),List.of())).thenReturn(Optional.of("b".repeat(64)));
        code(()->service.confirm(NO,owner,TOKEN,REV,true),ErrorCode.STATE_CONFLICT);
        when(states.read(1,owner)).thenReturn(GuideStateSnapshot.missing());
        code(()->service.confirm(NO,owner,TOKEN,REV,true),ErrorCode.STATE_CONFLICT);verify(proposals,never()).apply(anyLong(),any(),any(),any(),any());
    }
    @Test void lostResponseRetryReturnsSameStateButNeverRestoresAfterReset() {
        owned();var next=new GuideStateSnapshot(NEXT,3,slots,true);when(proposals.read(1,owner,TOKEN)).thenReturn(proposal(next));when(states.read(1,owner)).thenReturn(next);
        assertThat(service.confirm(NO,owner,TOKEN,REV,true)).isEqualTo(next);verifyNoInteractions(catalog);
        when(states.read(1,owner)).thenReturn(current);code(()->service.confirm(NO,owner,TOKEN,REV,true),ErrorCode.STATE_CONFLICT);
        verify(proposals,never()).apply(anyLong(),any(),any(),any(),any());
    }
    @Test void proposalAndSnapshotDomainRejectMalformedConfirmationData() {
        assertThatThrownBy(()->new GuideProposal("bad",REV,slots,STAMP,8,1,null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideProposal(TOKEN,REV,slots,STAMP,8,1,current)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void confirmationCannotBypassAnUnreconciledDurableTurn() {
        owned();doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Synthetic projection failure")).when(projections).reconcile(any(),eq(owner));
        code(()->service.confirm(NO,owner,TOKEN,REV,true),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verifyNoInteractions(proposals,catalog);verify(states,never()).read(anyLong(),any());
    }
    @Test void explicitEditsUseTheDistinctStorePathWithoutFabricatingPromptMetadata(){
        owned();var mapped=new GuideSlotMappingService.Result("REVIEW_REQUIRED",null,slots,true,null,null,"EXPLICIT_SLOT_EDIT");
        service.issue(NO,owner,REV,mapped);verify(proposals).issueExplicit(1,owner,current,slots,STAMP,Duration.ofSeconds(5));
        verify(proposals,never()).issue(anyLong(),any(),any(),any(),any(),anyLong(),anyInt(),any());
    }
}
