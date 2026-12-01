// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import com.example.smartmall.rag.api.ChatStreamRequest;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.RateLimitException;
// 引入 JSON 处理能力，编码历史快照并严格检查模型输出结构。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.*;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.CancellationException;
// 引入原子变量，协调流任务、取消和清理之间的跨线程竞争。
import java.util.concurrent.atomic.AtomicLong;
// 使用回调传递流事件，不绑定具体传输实现。
import java.util.function.Consumer;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;

/** Bounded questions, current product cards and exact product evidence; no generated suitability claims. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 执行导购计划，组合固定追问、商品资料摘录或普通搜索，并提交可回放的回答快照。
public class GuideConversationOrchestrationService {
    // 保存导购生成快照与状态校验事务。
    private final GuideTurnTransactionService turns;
    // 保存导购下一步计划器。
    private final GuideTurnPlanningService planning;
    // 保存固定追问主题选择器。
    private final GuideFollowUpService questions;
    // 保存商品资料摘录服务。
    private final GuideRecommendationEvidenceService evidence;
    // 保存匹配 SKU 的事实评估器。
    private final GuideCandidateAssessmentService assessments;
    // 保存普通搜索降级服务。
    private final GuideSearchFallbackService fallback;
    // 保存回答与证据原子提交服务。
    private final RagAnswerCompletionService completion;
    // 保存会话及消息持久化边界。
    private final RagConversationService conversations;
    // 保存JSON 转换与结构校验器。
    private final ObjectMapper json;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideConversationOrchestrationService(GuideTurnTransactionService turns,GuideTurnPlanningService planning,
            GuideFollowUpService questions,GuideRecommendationEvidenceService evidence,GuideCandidateAssessmentService assessments,GuideSearchFallbackService fallback,RagAnswerCompletionService completion,RagConversationService conversations,ObjectMapper json) {
        // 装配导购生成快照与状态校验事务、导购下一步计划器、固定追问主题选择器、商品资料摘录服务、匹配 SKU 的事实评估器、普通搜索降级服务、回答与证据原子提交服务、会话及消息持久化边界、JSON 转换与结构校验器。
        this.turns=turns;this.planning=planning;this.questions=questions;this.evidence=evidence;this.assessments=assessments;this.fallback=fallback;this.completion=completion;this.conversations=conversations;this.json=json;
    }
    // 执行已准入的生成工作，并按检索、生成、引用、完成的协议顺序发送事件。
    public void run(ChatStreamRequest request,ConversationOwner owner,String traceId,ChatMessage assistant,
            RagStreamExecutionService.CancellationToken token,Consumer<RagSseEvent> sink,RagSseEmitterBridge bridge,
            RagChatOrchestrationService.EventFactory events,Runnable fence) {
        // 为本轮记录单调耗时，并从一开始给业务事件编号。
        var timing=new RagStreamTiming();var sequence=new AtomicLong(1);
        try {
            // 验证本轮生成权，读取准入时已经提交的导购偏好与轮次快照。
            var state=turns.generatingSnapshot(assistant,owner,request.guideTurn().requestId());
            // 推送当前处理阶段，让前端显示检索、生成或降级状态；向调用方提供的事件出口传递本次协议事件。
            sink.accept(events.create(traceId,RagSseEventType.STATUS,sequence.getAndIncrement(),Map.of("stage","RETRIEVING")));
            // 检查取消；指定商品或额外约束超出导购范围时降级，否则用已确认状态规划下一步。
            token.throwIfCancelled();var plan=request.productId()!=null || request.constraints()!=null
                    ? new GuideTurnPlanningService.Plan("SEARCH_FALLBACK","UNSUPPORTED_REQUEST_SCOPE",0,false,false,false,List.of(),List.of())
                    : planning.plan(request.message(),state);
            // 仅候选展示计划检索商品专属证据；追问和普通搜索计划使用空证据集合。
            var explanations="CANDIDATES".equals(plan.outcome())?evidence.explain(plan.products(),()->{token.throwIfCancelled();fence.run();})
                    :new GuideRecommendationEvidenceService.Result(List.of(),List.of(),List.of());
            // 记录导购计划与证据检索累计耗时。
            int retrievalMs=timing.totalMs();
            // 发送检索完成事实，包括候选数量与耗时；向调用方提供的事件出口传递本次协议事件。
            sink.accept(events.create(traceId,RagSseEventType.RETRIEVAL,sequence.getAndIncrement(),Map.of("count",plan.candidateCount(),
                    "durationMs",retrievalMs,"queryPerformed",plan.queryPerformed(),"countScope","REVALIDATED_TOP_100_WINDOW")));
            // 检查调用是否已被取消，避免取消后继续检索、生成或推送；复核当前导购版本与归属，阻止状态变化后的旧工作继续。
            token.throwIfCancelled();fence.run();
            // 推送当前处理阶段，让前端显示检索、生成或降级状态；向调用方提供的事件出口传递本次协议事件。
            sink.accept(events.create(traceId,RagSseEventType.STATUS,sequence.getAndIncrement(),Map.of("stage","GENERATING")));
            // 记录模型生成阶段的单调时钟起点。
            timing.startGeneration();
            // 保留计划结果及原因，实际追问模板版本待主题选择后补齐。
            String outcome=plan.outcome(),reason=plan.reason();Long promptId=null;
            // 读取待返回的固定追问问题，作为本轮后续校验和返回的依据。
            List<GuideFollowUpService.Question> followups=List.of();
            // 只有需要澄清的计划调用模型选择追问主题。
            if("CLARIFY".equals(outcome)) {
                // 从许可主题选一至两个固定问题，选择失败可能把结果改为搜索降级。
                var selected=questions.select(request.message(),state,plan);outcome=selected.outcome();
                // 采用主题选择的结果、可用原因、固定问题和实际模板版本。
                reason=selected.reason()==null?reason:selected.reason();followups=selected.questions();promptId=selected.promptVersionId();
            }
            // 检查调用是否已被取消，避免取消后继续检索、生成或推送；记录生成阶段结束时间，供本轮追踪与完成事件统计。
            timing.finishGeneration();token.throwIfCancelled();
            // 仅搜索降级计划执行普通搜索，每次依赖调用均受取消与状态检查约束。
            var ordinary="SEARCH_FALLBACK".equals(outcome)?fallback.execute(request,state,()->{token.throwIfCancelled();fence.run();}):null;
            // 建立历史载荷并记录实际结果与原因。
            var payload=new LinkedHashMap<String,Object>();payload.put("outcome",outcome);payload.put("reason",reason);
            // 记录轮次、候选数与本轮是否真正执行查询。
            payload.put("guideRound",state.guideRound());payload.put("candidateCount",plan.candidateCount());payload.put("queryPerformed",plan.queryPerformed());
            // 数量仅覆盖复核后的前一百条窗口，同时保留窗口满载及索引过期标记。
            payload.put("countScope","REVALIDATED_TOP_100_WINDOW");payload.put("windowFull",plan.windowFull());payload.put("indexStale",plan.indexStale());
            // 写入待回答的固定问题和附资料摘录的商品卡。
            payload.put("questions",followups);payload.put("products",explanations.products());
            // 仅对候选展示结果生成同 SKU 约束、场景依据和价格比较快照。
            var assessment="CANDIDATES".equals(outcome)?assessments.assess(state.guideSlots(),explanations.products()):null;
            // 把本轮计划事实写入导购历史及 SSE 载荷。
            if(assessment!=null)payload.put("assessment",assessment);
            // 把本轮计划事实写入导购历史及 SSE 载荷。
            if("SEARCH_FALLBACK".equals(outcome))payload.put("fallbackAction","ORDINARY_SEARCH");
            // 把本轮计划事实写入导购历史及 SSE 载荷。
            if(ordinary!=null)payload.put("ordinarySearch",ordinary);
            // SSE deliberately accepts only JSON scalar/map/list values, never arbitrary Java DTOs.
            // 将载荷转换为只包含 JSON 标量、映射和列表的协议结构。
            Map<String,Object> wirePayload=json.convertValue(payload,new com.fasterxml.jackson.core.type.TypeReference<Map<String,Object>>(){});
            // 转换并校验 JSON 兼容结构，避免任意 Java 对象进入 SSE 载荷。
            json.convertValue(wirePayload,GuidePlanSnapshot.class);
            // 按追问、候选展示、搜索成功、未执行或不可用状态生成固定说明文本。
            String answer="CLARIFY".equals(outcome)?String.join("\n",followups.stream().map(GuideFollowUpService.Question::text).toList())
                    :"CANDIDATES".equals(outcome)?"本次检索窗口内有"+plan.candidateCount()+"个可用候选，展示向量排序靠前的"+plan.products().size()+"项商品。"
                    :ordinary==null?"本轮导购暂不继续追问。":"EXECUTED".equals(ordinary.state())?"已执行普通搜索，当前检索窗口内有"+ordinary.candidateCount()+"项商品满足已确认条件，展示前"+ordinary.products().size()+"项。"
                    :"UNAVAILABLE".equals(ordinary.state())?"普通搜索暂时不可用，请稍后重试或重置导购。":"当前请求无法直接执行普通搜索，请调整查询或请求范围。";
            // 逐项补充商品专属原文摘录，资料缺失或达到引用上限时明确说明。
            for(var product:explanations.products()){
                // 读取当前商品的原文资料摘录，作为本轮后续校验和返回的依据。
                var excerpt=product.recommendation();
                // 追加商品专属的原文摘录或明确缺失资料说明。
                answer+="\n"+product.product().title()+("AVAILABLE".equals(excerpt.state())?"：商品资料摘录["+excerpt.citationOrdinal()+"] "+excerpt.quote():"CITATION_LIMIT_REACHED".equals(excerpt.reason())?"：本次引用已达上限，未展示该商品资料摘录。":"：暂无可用的商品专属资料依据。");
            }
            // 附上校验后的约束、场景及价格比较事实，不生成推测性的适配结论。
            if(assessment!=null)answer+="\n"+assessments.render(assessment,explanations.products());
            // 追踪记录当前会话、归属、模板、候选与引用数，并累计普通搜索耗时。
            var trace=new TraceSnapshot(traceId,request.message(),assistant.sessionId(),owner.userId(),null,assistant.id(),"SEARCH","COMPLETED",
                    null,null,promptId,null,plan.candidateCount(),explanations.citations().size(),0,(int)Math.min(Integer.MAX_VALUE,(long)retrievalMs+(ordinary==null?0:ordinary.durationMs())),0,0,timing.generationMs(),timing.totalMs(),0,0,
                    "SEARCH_FALLBACK".equals(outcome)?"GUIDE_SEARCH_FALLBACK":null,null,null);
            // 事务内校验取消和导购栅栏，原子提交答案、命中、引用与导购计划历史快照。
            completion.completeGuidePlanWithEvidence(assistant,owner,answer,trace,explanations.candidates(),explanations.citations(),json.writeValueAsString(Map.of("guidePlan",wirePayload)),token::throwIfCancelled,fence);
            // 发送有序文本增量，前端据此追加本次回答；向调用方提供的事件出口传递本次协议事件。
            long eventSequence=sequence.getAndIncrement();sink.accept(events.create(traceId,RagSseEventType.TOKEN,eventSequence,Map.of("sequence",eventSequence,"text",answer)));
            // 按已提交引用顺序生成来源事件，序号对应答案中的引用标记。
            for(var citation:explanations.citations()){
                // 填写引用事件的来源、版本、商品或原文定位字段。
                var data=new LinkedHashMap<String,Object>();data.put("index",citation.ordinal());data.put("sourceId",citation.sourceId().toString());
                // 填写引用事件的来源、版本、商品或原文定位字段。
                data.put("versionId",citation.knowledgeVersionId().toString());data.put("chunkId",citation.chunkId().toString());
                // 填写引用事件的来源、版本、商品或原文定位字段。
                data.put("productId",citation.productId().toString());data.put("sourceTitle",citation.sourceTitleSnapshot());
                // 填写引用事件的来源、版本、商品或原文定位字段。
                data.put("sourceVersion",citation.sourceVersionSnapshot());data.put("quote",citation.quoteSnapshot());
                // 填写引用事件的来源、版本、商品或原文定位字段。
                if(citation.pageNo()!=null)data.put("pageNo",citation.pageNo());
                // 发送已提交的来源与引用定位，供前端展示证据；向调用方提供的事件出口传递本次协议事件。
                sink.accept(events.create(traceId,RagSseEventType.CITATION,sequence.getAndIncrement(),data));
            }
            // 发送完成终态及消息身份，本轮传输随后关闭；向调用方提供的事件出口传递本次协议事件。
            sink.accept(events.create(traceId,RagSseEventType.DONE,sequence.getAndIncrement(),Map.of("status","SEARCH_FALLBACK".equals(outcome)?"DEGRADED":"COMPLETED",
                    "messageId",assistant.messageNo(),"durationMs",timing.totalMs(),"guide",wirePayload)));
        // 保留取消语义向上传播，让调用方执行统一清理。
        }catch(CancellationException ex){
            // 按预期状态迁移助手消息，避免并发终态相互覆盖。
            try{conversations.transitionAssistantMessage(assistant.messageNo(),ChatMessageStatus.STREAMING,ChatMessageStatus.CANCELLED,"",0,null);}catch(RuntimeException ignored){}
            // 保留原始业务或取消异常，交给上层统一响应与资源清理。
            throw ex;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        }catch(Exception ex){
            // 将当前版本或生成权已变化的情况作为状态冲突处理。
            boolean stale=ex instanceof com.example.smartmall.shared.error.ApiException api && api.errorCode()==com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT;
            // 区分应用日配额耗尽、偏好目录已变化和其他导购依赖故障。
            String code=ex instanceof RateLimitException?"MODEL_DAILY_CALL_LIMIT":stale?"GUIDE_PREFERENCES_STALE":"GUIDE_DEPENDENCY_UNAVAILABLE";
            // 偏好目录失效时提示重新确认；其他依赖异常返回固定不可用说明。
            String message=stale?"导购偏好对应的目录已变化，请重新确认。":"Guide dependencies are temporarily unavailable.";
            // 按预期状态迁移助手消息，避免并发终态相互覆盖。
            conversations.transitionAssistantMessage(assistant.messageNo(),ChatMessageStatus.STREAMING,ChatMessageStatus.FAILED,message,0,"{\"code\":\""+code+"\"}");
            // 发送明确错误码、说明和是否允许重试的失败事件；向调用方提供的事件出口传递本次协议事件。
            if(!bridge.isClosed())sink.accept(events.create(traceId,RagSseEventType.ERROR,sequence.getAndIncrement(),Map.of("code",code,"message",message,"retryable",!stale && !(ex instanceof RateLimitException))));
        }
    }
}
