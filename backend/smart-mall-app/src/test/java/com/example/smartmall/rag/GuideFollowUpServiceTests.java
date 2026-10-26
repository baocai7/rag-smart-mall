package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.RateLimitException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.*;

class GuideFollowUpServiceTests {
    final GuideFollowUpPromptProvider prompts=mock(GuideFollowUpPromptProvider.class);
    final ChatClient chat=mock(ChatClient.class);
    final GuideFollowUpService service=new GuideFollowUpService(prompts,chat,new ObjectMapper());
    final GuideStateSnapshot state=new GuideStateSnapshot(UUID.randomUUID().toString(),1,GuideSlots.empty(),true);
    final GuideTurnPlanningService.Plan plan=new GuideTurnPlanningService.Plan("CLARIFY","MISSING_PREFERENCES",0,false,false,false,
            List.of(GuideQuestionTopic.CATEGORY,GuideQuestionTopic.BUDGET),List.of());
    @BeforeEach void active(){when(prompts.active()).thenReturn(Optional.of(new GuideSlotPromptProvider.Prompt(7,2,"Approved follow-up")));}
    void output(String body,String finish){when(chat.complete(any())).thenReturn(new ChatClient.ChatCompletion(body,finish,null));}
    @Test void modelSelectsOnlyAuthorizedTopicsAndServerRendersTheQuestionText(){
        output("{\"topics\":[\"CATEGORY\",\"BUDGET\"]}","stop");var result=service.select("推荐",state,plan);
        assertThat(result.outcome()).isEqualTo("CLARIFY");assertThat(result.questions()).hasSize(2);
        assertThat(result.questions().getFirst().text()).isEqualTo(GuideQuestionTopic.CATEGORY.question());assertThat(result.promptVersionId()).isEqualTo(7);
    }
    @Test void malformedPartialOrUnauthorizedOutputNeverProducesQuestions(){
        for(String value:List.of("{broken","{\"topics\":[]}","{\"topics\":[\"SPECS\"]}","{\"topics\":[\"BUDGET\",\"BUDGET\"]}",
                "{\"topics\":[\"CATEGORY\"],\"text\":\"invented\"}","{\"topics\":[\"CATEGORY\"],\"topics\":[\"BUDGET\"]}","{\"topics\":[\"CATEGORY\"]} {}")){
            output(value,"stop");var result=service.select("推荐",state,plan);assertThat(result.reason()).as(value).isEqualTo("INVALID_OUTPUT");assertThat(result.questions()).isEmpty();
        }
        output("{\"topics\":[\"CATEGORY\"]}","length");assertThat(service.select("推荐",state,plan).reason()).isEqualTo("INCOMPLETE_OUTPUT");
    }
    @Test void unavailablePromptStopsBeforeModelAndQuotaIsSanitized(){
        when(prompts.active()).thenReturn(Optional.empty());assertThat(service.select("推荐",state,plan).reason()).isEqualTo("PROMPT_UNAVAILABLE");verifyNoInteractions(chat);
        when(prompts.active()).thenReturn(Optional.of(new GuideSlotPromptProvider.Prompt(7,2,"Approved")));
        when(chat.complete(any())).thenThrow(new ChatProviderQuotaExhaustedException());assertThat(service.select("推荐",state,plan).reason()).isEqualTo("MODEL_QUOTA_EXHAUSTED");
    }
    @Test void dailyBudgetFailureKeepsItsRateLimitSignal(){
        var limit=new RateLimitException(60);when(chat.complete(any())).thenThrow(limit);
        assertThatThrownBy(()->service.select("推荐",state,plan)).isSameAs(limit);
    }
}
