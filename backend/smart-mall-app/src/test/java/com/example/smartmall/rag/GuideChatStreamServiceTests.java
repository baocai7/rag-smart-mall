package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.bootstrap.security.CorsProperties;
import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.*;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.*;

class GuideChatStreamServiceTests {
    final RagConversationOwnerResolver owners=mock(RagConversationOwnerResolver.class);
    final GuideTurnCommitService commits=mock(GuideTurnCommitService.class);
    final GuideTurnTransactionService transactions=mock(GuideTurnTransactionService.class);
    final RagChatStreamService streams=mock(RagChatStreamService.class);
    final GuideChatStreamService service=new GuideChatStreamService(owners,new CorsProperties(List.of("http://localhost:5173")),commits,transactions,streams);
    final String session="01M5N000000000000000000000",id=UUID.randomUUID().toString(),revision=UUID.randomUUID().toString();
    final ChatStreamRequest request=new ChatStreamRequest(session,"Synthetic message",null,"Synthetic constraints",new ChatStreamRequest.GuideTurnRequest(id,revision));
    final MockHttpServletRequest http=new MockHttpServletRequest();
    final MockHttpServletResponse response=new MockHttpServletResponse();
    final ConversationOwner user=new ConversationOwner(7L,null);
    final ChatMessage assistant=new ChatMessage(1,"01M5N000000000000000000001",2,1,ChatSenderType.ASSISTANT,null,"",ChatMessageStatus.PENDING,"01M5N000000000000000000002",0,null,null);

    @Test void absentOrUntrustedGuestOriginCannotCommitMessages(){
        when(owners.resolveExisting(http)).thenReturn(new ConversationOwner(null,new byte[32]));
        for(String origin:new String[]{null,"https://untrusted.invalid"}){
            http.removeHeader("Origin");if(origin!=null)http.addHeader("Origin",origin);
            assertThatThrownBy(()->service.open(request,http,response)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        }
        verifyNoInteractions(commits,transactions,streams);
    }
    @Test void missingExistingOwnerNeverMintsAGuestCredential(){
        when(owners.resolveExisting(http)).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Synthetic missing owner"));
        assertThatThrownBy(()->service.open(request,http,response)).isInstanceOf(ApiException.class);
        verify(owners,never()).resolve(any(),any());verifyNoInteractions(commits,transactions,streams);
    }
    @Test void uniqueClaimStartsExistingMessageAndPassesCurrentStateFence(){
        when(owners.resolveExisting(http)).thenReturn(user);
        when(transactions.claimGeneration(session,user,id)).thenReturn(new GuideTurnTransactionService.GenerationStart(assistant,true));
        service.open(request,http,response);
        verify(commits).commitChat(session,user,id,revision,request.message(),null,"Synthetic constraints");
        var fence=ArgumentCaptor.forClass(Runnable.class);verify(streams).openAdmitted(eq(request),eq(user),eq(assistant),fence.capture());
        fence.getValue().run();verify(transactions).checkGeneration(assistant,user,id);
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(response.getHeader("X-Assistant-Message-Id")).isEqualTo(assistant.messageNo());
    }
    @Test void existingClaimReplaysWithoutStartingAnotherWorker(){
        when(owners.resolveExisting(http)).thenReturn(user);
        when(transactions.claimGeneration(session,user,id)).thenReturn(new GuideTurnTransactionService.GenerationStart(assistant,false));
        service.open(request,http,response);
        verify(streams).replayAdmitted(assistant.traceId(),user);
        verify(streams,never()).openAdmitted(any(),any(),any(),any());
    }
}
