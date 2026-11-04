package com.example.smartmall.rag.application;

import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.RateLimitException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;

/** Bounded questions, current product cards and exact product evidence; no generated suitability claims. */
@Service
public class GuideConversationOrchestrationService {
    private final GuideTurnTransactionService turns;
    private final GuideTurnPlanningService planning;
    private final GuideFollowUpService questions;
    private final GuideRecommendationEvidenceService evidence;
    private final GuideCandidateAssessmentService assessments;
    private final GuideSearchFallbackService fallback;
    private final RagAnswerCompletionService completion;
    private final RagConversationService conversations;
    private final ObjectMapper json;
    public GuideConversationOrchestrationService(GuideTurnTransactionService turns,GuideTurnPlanningService planning,
            GuideFollowUpService questions,GuideRecommendationEvidenceService evidence,GuideCandidateAssessmentService assessments,GuideSearchFallbackService fallback,RagAnswerCompletionService completion,RagConversationService conversations,ObjectMapper json) {
        this.turns=turns;this.planning=planning;this.questions=questions;this.evidence=evidence;this.assessments=assessments;this.fallback=fallback;this.completion=completion;this.conversations=conversations;this.json=json;
    }
    public void run(ChatStreamRequest request,ConversationOwner owner,String traceId,ChatMessage assistant,
            RagStreamExecutionService.CancellationToken token,Consumer<RagSseEvent> sink,RagSseEmitterBridge bridge,
            RagChatOrchestrationService.EventFactory events,Runnable fence) {
        var timing=new RagStreamTiming();var sequence=new AtomicLong(1);
        try {
            var state=turns.generatingSnapshot(assistant,owner,request.guideTurn().requestId());
            sink.accept(events.create(traceId,RagSseEventType.STATUS,sequence.getAndIncrement(),Map.of("stage","RETRIEVING")));
            token.throwIfCancelled();var plan=request.productId()!=null || request.constraints()!=null
                    ? new GuideTurnPlanningService.Plan("SEARCH_FALLBACK","UNSUPPORTED_REQUEST_SCOPE",0,false,false,false,List.of(),List.of())
                    : planning.plan(request.message(),state);
            var explanations="CANDIDATES".equals(plan.outcome())?evidence.explain(plan.products(),()->{token.throwIfCancelled();fence.run();})
                    :new GuideRecommendationEvidenceService.Result(List.of(),List.of(),List.of());
            int retrievalMs=timing.totalMs();
            sink.accept(events.create(traceId,RagSseEventType.RETRIEVAL,sequence.getAndIncrement(),Map.of("count",plan.candidateCount(),
                    "durationMs",retrievalMs,"queryPerformed",plan.queryPerformed(),"countScope","REVALIDATED_TOP_100_WINDOW")));
            token.throwIfCancelled();fence.run();
            sink.accept(events.create(traceId,RagSseEventType.STATUS,sequence.getAndIncrement(),Map.of("stage","GENERATING")));
            timing.startGeneration();
            String outcome=plan.outcome(),reason=plan.reason();Long promptId=null;
            List<GuideFollowUpService.Question> followups=List.of();
            if("CLARIFY".equals(outcome)) {
                var selected=questions.select(request.message(),state,plan);outcome=selected.outcome();
                reason=selected.reason()==null?reason:selected.reason();followups=selected.questions();promptId=selected.promptVersionId();
            }
            timing.finishGeneration();token.throwIfCancelled();
            var ordinary="SEARCH_FALLBACK".equals(outcome)?fallback.execute(request,state,()->{token.throwIfCancelled();fence.run();}):null;
            var payload=new LinkedHashMap<String,Object>();payload.put("outcome",outcome);payload.put("reason",reason);
            payload.put("guideRound",state.guideRound());payload.put("candidateCount",plan.candidateCount());payload.put("queryPerformed",plan.queryPerformed());
            payload.put("countScope","REVALIDATED_TOP_100_WINDOW");payload.put("windowFull",plan.windowFull());payload.put("indexStale",plan.indexStale());
            payload.put("questions",followups);payload.put("products",explanations.products());
            var assessment="CANDIDATES".equals(outcome)?assessments.assess(state.guideSlots(),explanations.products()):null;
            if(assessment!=null)payload.put("assessment",assessment);
            if("SEARCH_FALLBACK".equals(outcome))payload.put("fallbackAction","ORDINARY_SEARCH");
            if(ordinary!=null)payload.put("ordinarySearch",ordinary);
            // SSE deliberately accepts only JSON scalar/map/list values, never arbitrary Java DTOs.
            Map<String,Object> wirePayload=json.convertValue(payload,new com.fasterxml.jackson.core.type.TypeReference<Map<String,Object>>(){});
            json.convertValue(wirePayload,GuidePlanSnapshot.class);
            String answer="CLARIFY".equals(outcome)?String.join("\n",followups.stream().map(GuideFollowUpService.Question::text).toList())
                    :"CANDIDATES".equals(outcome)?"本次检索窗口内有"+plan.candidateCount()+"个可用候选，展示向量排序靠前的"+plan.products().size()+"项商品。"
                    :ordinary==null?"本轮导购暂不继续追问。":"EXECUTED".equals(ordinary.state())?"已执行普通搜索，当前检索窗口内有"+ordinary.candidateCount()+"项商品满足已确认条件，展示前"+ordinary.products().size()+"项。"
                    :"UNAVAILABLE".equals(ordinary.state())?"普通搜索暂时不可用，请稍后重试或重置导购。":"当前请求无法直接执行普通搜索，请调整查询或请求范围。";
            for(var product:explanations.products()){
                var excerpt=product.recommendation();
                answer+="\n"+product.product().title()+("AVAILABLE".equals(excerpt.state())?"：商品资料摘录["+excerpt.citationOrdinal()+"] "+excerpt.quote():"CITATION_LIMIT_REACHED".equals(excerpt.reason())?"：本次引用已达上限，未展示该商品资料摘录。":"：暂无可用的商品专属资料依据。");
            }
            if(assessment!=null)answer+="\n"+assessments.render(assessment,explanations.products());
            var trace=new TraceSnapshot(traceId,request.message(),assistant.sessionId(),owner.userId(),null,assistant.id(),"SEARCH","COMPLETED",
                    null,null,promptId,null,plan.candidateCount(),explanations.citations().size(),0,(int)Math.min(Integer.MAX_VALUE,(long)retrievalMs+(ordinary==null?0:ordinary.durationMs())),0,0,timing.generationMs(),timing.totalMs(),0,0,
                    "SEARCH_FALLBACK".equals(outcome)?"GUIDE_SEARCH_FALLBACK":null,null,null);
            completion.completeGuidePlanWithEvidence(assistant,owner,answer,trace,explanations.candidates(),explanations.citations(),json.writeValueAsString(Map.of("guidePlan",wirePayload)),token::throwIfCancelled,fence);
            long eventSequence=sequence.getAndIncrement();sink.accept(events.create(traceId,RagSseEventType.TOKEN,eventSequence,Map.of("sequence",eventSequence,"text",answer)));
            for(var citation:explanations.citations()){
                var data=new LinkedHashMap<String,Object>();data.put("index",citation.ordinal());data.put("sourceId",citation.sourceId().toString());
                data.put("versionId",citation.knowledgeVersionId().toString());data.put("chunkId",citation.chunkId().toString());
                data.put("productId",citation.productId().toString());data.put("sourceTitle",citation.sourceTitleSnapshot());
                data.put("sourceVersion",citation.sourceVersionSnapshot());data.put("quote",citation.quoteSnapshot());
                if(citation.pageNo()!=null)data.put("pageNo",citation.pageNo());
                sink.accept(events.create(traceId,RagSseEventType.CITATION,sequence.getAndIncrement(),data));
            }
            sink.accept(events.create(traceId,RagSseEventType.DONE,sequence.getAndIncrement(),Map.of("status","SEARCH_FALLBACK".equals(outcome)?"DEGRADED":"COMPLETED",
                    "messageId",assistant.messageNo(),"durationMs",timing.totalMs(),"guide",wirePayload)));
        }catch(CancellationException ex){
            try{conversations.transitionAssistantMessage(assistant.messageNo(),ChatMessageStatus.STREAMING,ChatMessageStatus.CANCELLED,"",0,null);}catch(RuntimeException ignored){}
            throw ex;
        }catch(Exception ex){
            boolean stale=ex instanceof com.example.smartmall.shared.error.ApiException api && api.errorCode()==com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT;
            String code=ex instanceof RateLimitException?"MODEL_DAILY_CALL_LIMIT":stale?"GUIDE_PREFERENCES_STALE":"GUIDE_DEPENDENCY_UNAVAILABLE";
            String message=stale?"导购偏好对应的目录已变化，请重新确认。":"Guide dependencies are temporarily unavailable.";
            conversations.transitionAssistantMessage(assistant.messageNo(),ChatMessageStatus.STREAMING,ChatMessageStatus.FAILED,message,0,"{\"code\":\""+code+"\"}");
            if(!bridge.isClosed())sink.accept(events.create(traceId,RagSseEventType.ERROR,sequence.getAndIncrement(),Map.of("code",code,"message",message,"retryable",!stale && !(ex instanceof RateLimitException))));
        }
    }
}
