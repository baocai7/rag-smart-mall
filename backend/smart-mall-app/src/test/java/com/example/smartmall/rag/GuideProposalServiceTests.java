package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.*;
import org.junit.jupiter.api.Test;

class GuideProposalServiceTests {
    final GuideSlotMappingService mapping=mock(GuideSlotMappingService.class);
    final GuideSlotIncrementalMappingService incremental=mock(GuideSlotIncrementalMappingService.class);
    final GuideProposalTransactionService transactions=mock(GuideProposalTransactionService.class);
    final GuideProposalService service=new GuideProposalService(mapping,incremental,transactions);
    final ConversationOwner owner=new ConversationOwner(7L,null);
    @Test void invalidMessageAndOwnerRejectionCannotCallProvider() {
        assertThatThrownBy(()->service.preview("session",owner,null," ")).isInstanceOf(ApiException.class);
        doThrow(new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"missing")).when(transactions).check("session",owner,null);
        assertThatThrownBy(()->service.preview("session",owner,null,"耳机")).isInstanceOf(ApiException.class);verifyNoInteractions(mapping);
    }
    @Test void checksOwnerBeforeAndAfterModelAndIssuesOnlyServerMappedSlots() {
        var mapped=new GuideSlotMappingService.Result("REVIEW_REQUIRED",null,GuideSlots.empty(),true,8L,1);
        when(mapping.propose("耳机")).thenReturn(mapped);
        var proposal=new GuideProposal("00000000-0000-0000-0000-000000000002","00000000-0000-0000-0000-000000000001",GuideSlots.empty(),"a".repeat(64),8,1,null);
        when(transactions.issue("session",owner,null,mapped)).thenReturn(new GuideProposalStore.Issued(proposal,1000));
        var preview=service.preview("session",owner,null,"耳机");assertThat(preview.proposalToken()).isEqualTo(proposal.token());assertThat(preview.expiresInMillis()).isEqualTo(1000);
        var order=inOrder(transactions,mapping);order.verify(transactions).check("session",owner,null);order.verify(mapping).propose("耳机");order.verify(transactions).issue("session",owner,null,mapped);
    }
    @Test void mergeReadsOwnerBoundBaseBeforeModelAndStillUsesCurrentRevisionForIssue() {
        var state=new GuideStateSnapshot("00000000-0000-0000-0000-000000000001",2,GuideSlots.empty(),true);
        var mapped=new GuideSlotMappingService.Result("REVIEW_REQUIRED",null,GuideSlots.empty(),true,8L,1);
        when(transactions.snapshot("session",owner,state.revision())).thenReturn(state);when(incremental.propose("场景通勤",state.guideSlots())).thenReturn(mapped);
        var proposal=new GuideProposal("00000000-0000-0000-0000-000000000002",state.revision(),GuideSlots.empty(),"a".repeat(64),8,1,null);
        when(transactions.issue("session",owner,state.revision(),mapped)).thenReturn(new GuideProposalStore.Issued(proposal,1000));
        var preview=service.preview("session",owner,state.revision(),"场景通勤","MERGE");assertThat(preview.updateMode()).isEqualTo("MERGE");
        var order=inOrder(transactions,incremental);order.verify(transactions).snapshot("session",owner,state.revision());order.verify(incremental).propose("场景通勤",state.guideSlots());order.verify(transactions).issue("session",owner,state.revision(),mapped);verifyNoInteractions(mapping);
    }
    @Test void invalidModeAndStaleMergeSnapshotCannotCallExtraction() {
        assertThatThrownBy(()->service.preview("session",owner,null,"耳机","merge")).isInstanceOf(ApiException.class);
        when(transactions.snapshot("session",owner,null)).thenThrow(new ApiException(ErrorCode.STATE_CONFLICT,"stale"));
        assertThatThrownBy(()->service.preview("session",owner,null,"耳机","MERGE")).isInstanceOf(ApiException.class);verifyNoInteractions(mapping,incremental);
    }
    @Test void mergeNoChangeRechecksOwnershipAndNeverIssuesAToken() {
        var state=GuideStateSnapshot.missing();when(transactions.snapshot("session",owner,null)).thenReturn(state);
        when(incremental.propose("耳机",state.guideSlots())).thenReturn(new GuideSlotMappingService.Result("SEARCH_FALLBACK","NO_SLOT_CHANGES",null,false,8L,1));
        var preview=service.preview("session",owner,null,"耳机","MERGE");assertThat(preview.proposalToken()).isNull();verify(transactions).check("session",owner,null);verify(transactions,never()).issue(any(),any(),any(),any());
    }
    @Test void fallbackDoesNotIssueProposalButStillRechecksOwner() {
        when(mapping.propose("耳机")).thenReturn(new GuideSlotMappingService.Result("SEARCH_FALLBACK","MODEL_UNAVAILABLE",null,false,null,null));
        var result=service.preview("session",owner,null,"耳机");assertThat(result.proposalToken()).isNull();assertThat(result.reason()).isEqualTo("MODEL_UNAVAILABLE");
        verify(transactions,times(2)).check("session",owner,null);verify(transactions,never()).issue(any(),any(),any(),any());
    }
}
