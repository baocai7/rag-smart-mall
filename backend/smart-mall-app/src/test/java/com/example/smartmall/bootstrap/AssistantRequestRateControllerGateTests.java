package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.rag.api.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.bootstrap.security.CorsProperties;
import com.example.smartmall.shared.model.*;
import com.example.smartmall.shared.error.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class AssistantRequestRateControllerGateTests {
    final RagChatStreamService streams=mock(RagChatStreamService.class);
    final GuideChatStreamService guides=mock(GuideChatStreamService.class);
    final RagConversationOwnerResolver owners=mock(RagConversationOwnerResolver.class);
    final AssistantEntryGate entries=mock(AssistantEntryGate.class);
    final AssistantRequestRateGate rates=mock(AssistantRequestRateGate.class);
    final HttpServletRequest request=mock(HttpServletRequest.class);
    final HttpServletResponse response=mock(HttpServletResponse.class);
    final GuideProposalService proposals=mock(GuideProposalService.class);
    final GuideProposalTransactionService transactions=mock(GuideProposalTransactionService.class);
    final ConversationOwner user=new ConversationOwner(7L,null);
    RagChatController chat(){when(request.getRemoteAddr()).thenReturn("203.0.113.7");return new RagChatController(streams,owners,guides,entries,rates);}
    RagGuideProposalController proposal(){when(request.getRemoteAddr()).thenReturn("203.0.113.7");when(owners.resolveExisting(request)).thenReturn(user);return new RagGuideProposalController(proposals,transactions,owners,new CorsProperties(List.of("http://localhost:5173")),entries,rates);}
    @Test void normalAndGuideChargeAfterEntryGateAndBeforeOpening() {
        var c=chat();var normal=new ChatStreamRequest("s","synthetic",null,null);var guide=new ChatStreamRequest("s","synthetic",null,null,new ChatStreamRequest.GuideTurnRequest("r","v"));
        c.stream(normal,request,response);c.stream(guide,request,response);
        var order=inOrder(entries,rates,streams,guides);order.verify(entries).check(false);order.verify(rates).check("203.0.113.7");order.verify(streams).open(normal,request,response);order.verify(entries).check(true);order.verify(rates).check("203.0.113.7");order.verify(guides).open(guide,request,response);
        verify(request,never()).getHeader("X-Forwarded-For");verify(request,never()).getHeader("Forwarded");
    }
    @Test void limitedStreamNeverCallsTheBusinessOrOwnerServices() {
        var c=chat();doThrow(new RateLimitException(20)).when(rates).check(anyString());
        assertThatThrownBy(()->c.stream(new ChatStreamRequest("s","synthetic",null,null),request,response)).isInstanceOf(RateLimitException.class);
        verifyNoInteractions(streams,guides,owners);
    }
    @Test void entryDenialDoesNotConsumeHourlyQuota() {
        var c=chat();doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"disabled")).when(entries).check(false);
        assertThatThrownBy(()->c.stream(new ChatStreamRequest("s","synthetic",null,null),request,response)).isInstanceOf(ApiException.class);verifyNoInteractions(rates,streams,guides);
    }
    @Test void previewChargesBeforeCallingProposalService() {
        var c=proposal();c.preview("s",new RagGuideProposalController.PreviewRequest(null,"synthetic",null),request);
        var order=inOrder(owners,entries,rates,proposals);order.verify(owners).resolveExisting(request);order.verify(entries).check(true);order.verify(rates).check("203.0.113.7");order.verify(proposals).preview("s",user,null,"synthetic",null);
    }
    @Test void limitedPreviewNeverCreatesAProposal() {
        var c=proposal();doThrow(new RateLimitException(20)).when(rates).check(anyString());
        assertThatThrownBy(()->c.preview("s",new RagGuideProposalController.PreviewRequest(null,"synthetic",null),request)).isInstanceOf(RateLimitException.class);verifyNoInteractions(proposals,transactions);
    }
    @Test void confirmationAndReplayDoNotChargeEvenIfHourlyQuotaIsExhausted() {
        var c=proposal();doThrow(new RateLimitException(20)).when(rates).check(anyString());
        c.confirm("s",new RagGuideProposalController.ConfirmRequest("p","r",new ObjectMapper().getNodeFactory().booleanNode(true)),request);
        chat().replay("trace",null,request);verify(transactions).confirm("s",user,"p","r",true);verify(streams).replay("trace",null,user);verifyNoInteractions(rates);
    }
    @Test void malformedPreviewAndUntrustedGuestOriginNeverCharge() {
        var c=proposal();assertThatThrownBy(()->c.preview("s",new RagGuideProposalController.PreviewRequest(null,"synthetic",new ObjectMapper().getNodeFactory().booleanNode(true)),request)).isInstanceOf(ApiException.class);
        when(owners.resolveExisting(request)).thenReturn(new ConversationOwner(null,new byte[32]));
        assertThatThrownBy(()->c.preview("s",new RagGuideProposalController.PreviewRequest(null,"synthetic",null),request)).isInstanceOf(ApiException.class);verifyNoInteractions(rates,entries,proposals,transactions);
    }
}
