package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.rag.api.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.bootstrap.security.CorsProperties;
import com.example.smartmall.shared.model.AssistantEntryGate;
import com.example.smartmall.shared.error.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class AssistantEntryControllerGateTests {
    final RagChatStreamService streams=mock(RagChatStreamService.class);
    final GuideChatStreamService guides=mock(GuideChatStreamService.class);
    final RagConversationOwnerResolver owners=mock(RagConversationOwnerResolver.class);
    final AssistantEntryGate entries=mock(AssistantEntryGate.class);
    final HttpServletRequest request=mock(HttpServletRequest.class);
    final HttpServletResponse response=mock(HttpServletResponse.class);
    final GuideProposalService proposals=mock(GuideProposalService.class);
    final GuideProposalTransactionService transactions=mock(GuideProposalTransactionService.class);
    final ConversationOwner user=new ConversationOwner(7L,null);
    @Test void normalAndGuideUseSeparateGateKinds(){var c=new RagChatController(streams,owners,guides,entries);var normal=new ChatStreamRequest("s","synthetic",null,null);var guide=new ChatStreamRequest("s","synthetic",null,null,new ChatStreamRequest.GuideTurnRequest("r","v"));c.stream(normal,request,response);c.stream(guide,request,response);var order=inOrder(entries,streams,guides);order.verify(entries).check(false);order.verify(streams).open(normal,request,response);order.verify(entries).check(true);order.verify(guides).open(guide,request,response);}
    @Test void disabledPostDoesNotEnterEitherStreamService(){doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"disabled")).when(entries).check(false);var c=new RagChatController(streams,owners,guides,entries);assertThatThrownBy(()->c.stream(new ChatStreamRequest("s","synthetic",null,null),request,response)).isInstanceOf(ApiException.class);verifyNoInteractions(streams,guides,owners);}
    @Test void getReplayDoesNotCheckSwitches(){var c=new RagChatController(streams,owners,guides,entries);when(owners.resolveExisting(request)).thenReturn(user);c.replay("trace",null,request);verify(streams).replay("trace",null,user);verifyNoInteractions(entries);}
    @Test void proposalAndConfirmationCheckBeforeMutation(){when(owners.resolveExisting(request)).thenReturn(user);var c=new RagGuideProposalController(proposals,transactions,owners,new CorsProperties(List.of("http://localhost:5173")),entries);doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"disabled")).when(entries).check(true);assertThatThrownBy(()->c.preview("s",new RagGuideProposalController.PreviewRequest(null,"synthetic",null),request)).isInstanceOf(ApiException.class);assertThatThrownBy(()->c.confirm("s",new RagGuideProposalController.ConfirmRequest("p","r",new ObjectMapper().getNodeFactory().booleanNode(true)),request)).isInstanceOf(ApiException.class);verifyNoInteractions(proposals,transactions);}
    @Test void guestOriginStillCheckedBeforeProposalGate(){when(owners.resolveExisting(request)).thenReturn(new ConversationOwner(null,new byte[32]));var c=new RagGuideProposalController(proposals,transactions,owners,new CorsProperties(List.of("http://localhost:5173")),entries);assertThatThrownBy(()->c.preview("s",new RagGuideProposalController.PreviewRequest(null,"synthetic",null),request)).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED);verifyNoInteractions(entries,proposals,transactions);}
    @Test void legacyExplicitControllerConstructorPreservesOldBehavior(){new RagChatController(streams,owners,guides).stream(new ChatStreamRequest("s","synthetic",null,null),request,response);verify(streams).open(any(),eq(request),eq(response));}
}
