package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class GuideConversationOrchestrationServiceTests {
    final GuideTurnTransactionService turns=mock(GuideTurnTransactionService.class);
    final GuideTurnPlanningService planning=mock(GuideTurnPlanningService.class);
    final GuideFollowUpService followups=mock(GuideFollowUpService.class);
    final GuideSearchFallbackService fallback=mock(GuideSearchFallbackService.class);
    final RagAnswerCompletionService completion=mock(RagAnswerCompletionService.class);
    final RagConversationService conversations=mock(RagConversationService.class);
    final ObjectMapper json=new ObjectMapper();
    GuideConversationOrchestrationService service=new GuideConversationOrchestrationService(turns,planning,followups,new GuideRecommendationEvidenceService((text,product)->new RagKnowledgeRetrievalPort.RetrievalResult(0,0,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.CLARIFY,List.of(),"none"))),new GuideCandidateAssessmentService(),fallback,completion,conversations,json);
    final TraceIdGenerator ids=new TraceIdGenerator();final String trace=ids.next(),session=ids.next(),requestId=UUID.randomUUID().toString();
    final ConversationOwner owner=new ConversationOwner(7L,null);
    final ChatMessage assistant=new ChatMessage(1,ids.next(),2,1,ChatSenderType.ASSISTANT,null,"",ChatMessageStatus.STREAMING,trace,0,null,null);
    final ChatStreamRequest request=new ChatStreamRequest(session,"推荐耳机",null,null,new ChatStreamRequest.GuideTurnRequest(requestId,UUID.randomUUID().toString()));
    final GuideStateSnapshot state=new GuideStateSnapshot(UUID.randomUUID().toString(),1,GuideSlots.empty(),true);
    Map<?,?> run(GuideTurnPlanningService.Plan plan){
        var activeState="CANDIDATES".equals(plan.outcome())?new GuideStateSnapshot(state.revision(),1,new GuideSlots("7",new BigDecimal("80"),new BigDecimal("120"),"commute",Map.of(),List.of(),true),true):state;
        when(turns.generatingSnapshot(assistant,owner,requestId)).thenReturn(activeState);when(planning.plan(request.message(),activeState)).thenReturn(plan);
        var bridge=RagSseEmitterBridge.fromEmitter(mock(SseEmitter.class));
        bridge.send(new RagSseEvent(ids.next(),RagSseEventType.ACCEPTED,0,trace,Map.of("sessionId",session,"messageId",assistant.messageNo())));
        service.run(request,owner,trace,assistant,new RagStreamExecutionService.CancellationToken(),bridge::send,bridge,
                (t,type,seq,data)->new RagSseEvent(ids.next(),type,seq,t,data),()->{});
        assertThat(bridge.stream().snapshot().stream().filter(e->e.type()!=RagSseEventType.CITATION).toList()).extracting(RagSseEvent::type).containsExactly(RagSseEventType.ACCEPTED,RagSseEventType.STATUS,
                RagSseEventType.RETRIEVAL,RagSseEventType.STATUS,RagSseEventType.TOKEN,RagSseEventType.DONE);
        return (Map<?,?>)bridge.stream().snapshot().getLast().data().get("guide");
    }
    @Test void candidateDtosBecomeJsonCompatibleValuesBeforeDoneIsEmitted(){
        var product=new GuideProductCard(new PublicProductCard("9","Synthetic","Allowed","","7","Synthetic","","91"),new BigDecimal("100"));
        var wire=run(new GuideTurnPlanningService.Plan("CANDIDATES","SUFFICIENT_WINDOW",1,true,false,false,List.of(),List.of(product)));
        var node=json.valueToTree(wire);assertThat(node.path("products").get(0).path("product").path("defaultSkuId").asText()).isEqualTo("91");
        assertThat(node.path("products").get(0).path("matchingPrice").decimalValue()).isEqualByComparingTo("100");
        assertThat(node.path("assessment").path("basis").asText()).isEqualTo("CURRENT_CATALOG_SAME_SKU");
        assertThat(node.path("assessment").path("scenarioMatches").get(0).path("state").asText()).isEqualTo("UNAVAILABLE");
        verifyNoInteractions(followups);verify(conversations,never()).transitionAssistantMessage(any(),any(),any(),any(),anyInt(),any());
    }
    @Test void committedExtractiveEvidenceUsesTokenThenCitationThenDoneTransportContract(){
        String quote="Synthetic excerpt";
        var retrieval=(RagKnowledgeRetrievalPort)(text,product)->new RagKnowledgeRetrievalPort.RetrievalResult(1,1,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.ALLOW,
                List.of(new RagKnowledgeRetrievalPort.Candidate("10","20","30",1,1,GuideRecommendationEvidenceServiceTests.hash(quote),quote,.9,true,product,quote,"Synthetic source",1)),"ok"));
        service=new GuideConversationOrchestrationService(turns,planning,followups,new GuideRecommendationEvidenceService(retrieval),new GuideCandidateAssessmentService(),fallback,completion,conversations,json);
        var product=new GuideProductCard(new PublicProductCard("9","Synthetic","Allowed","","7","Synthetic","","91"),new BigDecimal("100"));
        var wire=run(new GuideTurnPlanningService.Plan("CANDIDATES","SUFFICIENT_WINDOW",1,true,false,false,List.of(),List.of(product)));
        assertThat(json.valueToTree(wire).path("products").get(0).path("recommendation").path("citationOrdinal").asInt()).isEqualTo(1);
        verify(completion).completeGuidePlanWithEvidence(eq(assistant),eq(owner),contains(quote),any(),argThat(c->c.size()==1 && !c.getFirst().hit().selectedForPrompt()),argThat(c->c.size()==1),anyString(),any(),any());
        verify(conversations,never()).transitionAssistantMessage(any(),any(),any(),any(),anyInt(),any());
    }
    @Test void fallbackFactsAreCompletedAndReturnedWithoutRecommendationRetrieval(){
        var ordinary=new GuidePlanSnapshot.OrdinarySearch("EXECUTED","NO_CANDIDATES_IN_WINDOW",0,"REVALIDATED_BM25_TOP_100_WINDOW",false,false,List.of(),2);
        when(fallback.execute(eq(request),eq(state),any())).thenReturn(ordinary);
        var wire=run(new GuideTurnPlanningService.Plan("SEARCH_FALLBACK","ROUND_LIMIT",25,true,false,false,List.of(),List.of()));
        assertThat(json.valueToTree(wire).path("ordinarySearch").path("state").asText()).isEqualTo("EXECUTED");
        verifyNoInteractions(followups);verify(completion).completeGuidePlanWithEvidence(eq(assistant),eq(owner),contains("已执行普通搜索"),any(),eq(List.of()),eq(List.of()),contains("ordinarySearch"),any(),any());
    }
    @Test void questionDtosPassStrictSseFreezeWithoutInventedTextOrCitations(){
        var plan=new GuideTurnPlanningService.Plan("CLARIFY","MISSING_CATEGORY",0,false,false,false,List.of(GuideQuestionTopic.CATEGORY),List.of());
        when(followups.select(request.message(),state,plan)).thenReturn(new GuideFollowUpService.Result("CLARIFY",null,List.of(new GuideFollowUpService.Question("CATEGORY",GuideQuestionTopic.CATEGORY.question())),7L));
        var wire=run(plan);assertThat(json.valueToTree(wire).path("questions").get(0).path("text").asText()).isEqualTo(GuideQuestionTopic.CATEGORY.question());
    }
}
