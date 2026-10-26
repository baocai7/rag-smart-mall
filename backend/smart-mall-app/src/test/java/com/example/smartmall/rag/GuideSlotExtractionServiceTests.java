package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.RateLimitException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;

class GuideSlotExtractionServiceTests {
    final ChatClient chat=mock(ChatClient.class);
    final GuideSlotPromptProvider prompts=mock(GuideSlotPromptProvider.class);
    final ObjectMapper mapper=new ObjectMapper();
    final GuideSlotExtractionService service=new GuideSlotExtractionService(chat,prompts,new GuideSlotProposalParser(mapper),mapper);
    @BeforeEach void active(){when(prompts.active()).thenReturn(Optional.of(new GuideSlotPromptProvider.Prompt(10,2,"Approved synthetic extraction")));}
    ChatClient.ChatCompletion completion(String text,String finish){return new ChatClient.ChatCompletion(text,finish,ChatClient.Usage.empty());}
    @Test void activePromptAndCurrentMessageProduceVersionedQuotedProposal()throws Exception{
        when(chat.complete(any())).thenReturn(completion(VALID,"stop"));var result=service.extract(MESSAGE);
        assertThat(result.outcome()).isEqualTo("PROPOSED");assertThat(result.promptVersionId()).isEqualTo(10L);assertThat(result.promptVersion()).isEqualTo(2);
        var captured=ArgumentCaptor.forClass(ChatClient.ChatRequest.class);verify(chat).complete(captured.capture());var request=captured.getValue();
        assertThat(request.messages()).extracting(ChatClient.Message::role).containsExactly("system","user");
        assertThat(mapper.readTree(request.messages().get(1).content()).path("message").asText()).isEqualTo(MESSAGE);
        assertThat(request.temperature()).isZero();assertThat(request.maxTokens()).isEqualTo(2048);
        assertThat(result.proposal().category().value()).isEqualTo("耳机");
    }
    @Test void missingOrFailedPromptBlocksModelCalls(){
        when(prompts.active()).thenReturn(Optional.empty());assertThat(service.extract(MESSAGE).reason()).isEqualTo("PROMPT_UNAVAILABLE");
        when(prompts.active()).thenThrow(new IllegalStateException("synthetic private JDBC detail"));
        assertThat(service.extract(MESSAGE).reason()).isEqualTo("PROMPT_UNAVAILABLE");verifyNoInteractions(chat);
    }
    @Test void quotaAndProviderFailuresGiveSanitizedSearchFallbackDecisions(){
        when(chat.complete(any())).thenThrow(new ChatProviderQuotaExhaustedException());var quota=service.extract(MESSAGE);
        assertThat(quota.outcome()).isEqualTo("SEARCH_FALLBACK");assertThat(quota.reason()).isEqualTo("MODEL_QUOTA_EXHAUSTED");assertThat(quota.proposal()).isNull();
        doThrow(new IllegalStateException("synthetic provider secret")).when(chat).complete(any());
        assertThat(service.extract(MESSAGE).reason()).isEqualTo("MODEL_UNAVAILABLE");
    }
    @Test void malformedPartialOrEmptyCompletionNeverAppliesPartialPreferences(){
        when(chat.complete(any())).thenReturn(completion(VALID.replace("\"min\":80","\"min\":1"),"stop"));
        assertThat(service.extract(MESSAGE).reason()).isEqualTo("INVALID_OUTPUT");assertThat(service.extract(MESSAGE).proposal()).isNull();
        when(chat.complete(any())).thenReturn(completion(VALID,"length"));assertThat(service.extract(MESSAGE).reason()).isEqualTo("INCOMPLETE_OUTPUT");
        when(chat.complete(any())).thenReturn(completion(EMPTY,"stop"));assertThat(service.extract("你好").reason()).isEqualTo("NO_EXPLICIT_SLOTS");
    }
    @Test void invalidInputIsRejectedBeforePromptOrProviderAccess(){
        assertThatThrownBy(()->service.extract(" ")).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->service.extract("x".repeat(2001))).isInstanceOf(ApiException.class);
        verifyNoInteractions(chat);verify(prompts,never()).active();
    }
    @Test void dailyBudgetLimitPreservesRateLimitAndRetryAfter(){
        var limit=new RateLimitException(60);when(chat.complete(any())).thenThrow(limit);
        assertThatThrownBy(()->service.extract(MESSAGE)).isSameAs(limit);
        assertThat(limit.retryAfterSeconds()).isEqualTo(60);
    }
}
