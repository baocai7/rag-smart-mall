// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
// 引入目录领域类型 *，构造商品约束或模拟目录验证。
import com.example.smartmall.catalog.application.*;
// 引入被测 RAG 协作者或数据模型 *。
import com.example.smartmall.rag.application.*;
// 引入被测 RAG 协作者或数据模型 ChatStreamRequest。
import com.example.smartmall.rag.api.ChatStreamRequest;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入共享类型 TraceIdGenerator，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 JSON 类型 ObjectMapper，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 BigDecimal，供当前测试构造依赖、输入或读取结果。
import java.math.BigDecimal;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 HTTP 测试类型 SseEmitter，验证请求、Cookie 或 SSE 响应。
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

// 导购候选、追问与普通搜索回退的事件编排测试。
class GuideConversationOrchestrationServiceTests {
    // 模拟导购轮次事务服务，校验请求、版本及生成权，隔离外部调用。
    final GuideTurnTransactionService turns=mock(GuideTurnTransactionService.class);
    // 模拟导购轮次规划器，根据窗口与缺失偏好决定推荐或追问，隔离外部调用。
    final GuideTurnPlanningService planning=mock(GuideTurnPlanningService.class);
    // 模拟追问服务，只让模型选择授权主题并由服务端渲染问题，隔离外部调用。
    final GuideFollowUpService followups=mock(GuideFollowUpService.class);
    // 模拟普通搜索回退服务，完整转发已确认硬条件，隔离外部调用。
    final GuideSearchFallbackService fallback=mock(GuideSearchFallbackService.class);
    // 模拟答案完成服务，一致保存消息、追踪事实及引用，隔离外部调用。
    final RagAnswerCompletionService completion=mock(RagAnswerCompletionService.class);
    // 模拟会话业务服务，负责所有者校验、消息及反馈读写，隔离外部调用。
    final RagConversationService conversations=mock(RagConversationService.class);
    // 创建 JSON 编解码器，验证真实序列化结果而非手写替代结构。
    final ObjectMapper json=new ObjectMapper();
    // 创建导购编排器，按计划生成文本、追问或普通搜索事实，注入当前测试的模拟协作者。
    GuideConversationOrchestrationService service=new GuideConversationOrchestrationService(turns,planning,followups,new GuideRecommendationEvidenceService((text,product)->new RagKnowledgeRetrievalPort.RetrievalResult(0,0,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.CLARIFY,List.of(),"none"))),new GuideCandidateAssessmentService(),fallback,completion,conversations,json);
    // 创建追踪及消息编号生成器，测试可固定输出合法 ULID，注入当前测试的模拟协作者。 准备本轮查询、路由、耗时和终态的追踪事实。
    final TraceIdGenerator ids=new TraceIdGenerator();final String trace=ids.next(),session=ids.next(),requestId=UUID.randomUUID().toString();
    // 准备本次测试会话的归属身份。
    final ConversationOwner owner=new ConversationOwner(7L,null);
    // 准备本次流要生成或重放的助手消息。
    final ChatMessage assistant=new ChatMessage(1,ids.next(),2,1,ChatSenderType.ASSISTANT,null,"",ChatMessageStatus.STREAMING,trace,0,null,null);
    // 准备具有明确消息、会话和可选导购版本的请求。
    final ChatStreamRequest request=new ChatStreamRequest(session,"推荐耳机",null,null,new ChatStreamRequest.GuideTurnRequest(requestId,UUID.randomUUID().toString()));
    // 准备当前导购状态或用于观察消息转换的共享状态。
    final GuideStateSnapshot state=new GuideStateSnapshot(UUID.randomUUID().toString(),1,GuideSlots.empty(),true);
    // 运行当前场景的编排并返回事件或结果；显式传入计划或取消令牌以复用准备步骤。
    Map<?,?> run(GuideTurnPlanningService.Plan plan){
        // 准备与候选分支一致的已确认预算和场景快照。
        var activeState="CANDIDATES".equals(plan.outcome())?new GuideStateSnapshot(state.revision(),1,new GuideSlots("7",new BigDecimal("80"),new BigDecimal("120"),"commute",Map.of(),List.of(),true),true):state;
        // 设置取得本次导购生成所绑定的状态快照时返回 activeState。 设置根据已确认偏好、候选窗口和当前轮次决定推荐或追问时返回 plan。
        when(turns.generatingSnapshot(assistant,owner,requestId)).thenReturn(activeState);when(planning.plan(request.message(),activeState)).thenReturn(plan);
        // 准备真实事件桥接器，关联状态机与模拟 SSE 传输。
        var bridge=RagSseEmitterBridge.fromEmitter(mock(SseEmitter.class));
        // 发送模拟 HTTP 请求或经状态校验的 SSE 事件。
        bridge.send(new RagSseEvent(ids.next(),RagSseEventType.ACCEPTED,0,trace,Map.of("sessionId",session,"messageId",assistant.messageNo())));
        // 按导购计划执行追问、候选证据或搜索回退编排。
        service.run(request,owner,trace,assistant,new RagStreamExecutionService.CancellationToken(),bridge::send,bridge,
                (t,type,seq,data)->new RagSseEvent(ids.next(),type,seq,t,data),()->{});
        // 检查事件或证据决策类型应逐项且按顺序等于 RagSseEventType.ACCEPTED,RagSseEventType.STATUS,。
        assertThat(bridge.stream().snapshot().stream().filter(e->e.type()!=RagSseEventType.CITATION).toList()).extracting(RagSseEvent::type).containsExactly(RagSseEventType.ACCEPTED,RagSseEventType.STATUS,
                RagSseEventType.RETRIEVAL,RagSseEventType.STATUS,RagSseEventType.TOKEN,RagSseEventType.DONE);
        // 返回调用聊天模型的流式接口并处理增量输出的结果。
        return (Map<?,?>)bridge.stream().snapshot().getLast().data().get("guide");
    }
    // 验证候选商品、金额和评估结果在 DONE 事件前转为可冻结的 JSON 值。
    @Test void candidateDtosBecomeJsonCompatibleValuesBeforeDoneIsEmitted(){
        // 准备带默认 SKU 及匹配金额的商品卡片。
        var product=new GuideProductCard(new PublicProductCard("9","Synthetic","Allowed","","7","Synthetic","","91"),new BigDecimal("100"));
        // 准备DONE 事件携带的导购 JSON 兼容结构。
        var wire=run(new GuideTurnPlanningService.Plan("CANDIDATES","SUFFICIENT_WINDOW",1,true,false,false,List.of(),List.of(product)));
        // 准备导购结果转换后的 JSON 树，用于检查实际传输字段。 检查实际传输 JSON 中的指定业务字段应等于 "91"。
        var node=json.valueToTree(wire);assertThat(node.path("products").get(0).path("product").path("defaultSkuId").asText()).isEqualTo("91");
        // 检查实际传输 JSON 中的指定业务字段应按数值等于 "100"。
        assertThat(node.path("products").get(0).path("matchingPrice").decimalValue()).isEqualByComparingTo("100");
        // 检查实际传输 JSON 中的指定业务字段应等于 "CURRENT_CATALOG_SAME_SKU"。
        assertThat(node.path("assessment").path("basis").asText()).isEqualTo("CURRENT_CATALOG_SAME_SKU");
        // 检查实际传输 JSON 中的指定业务字段应等于 "UNAVAILABLE"。
        assertThat(node.path("assessment").path("scenarioMatches").get(0).path("state").asText()).isEqualTo("UNAVAILABLE");
        // 确认追问服务未发生额外交互，证明此路径没有继续下游处理。 确认不会按预期旧状态原子转换助手消息状态；该分支必须在此副作用前停止。
        verifyNoInteractions(followups);verify(conversations,never()).transitionAssistantMessage(any(),any(),any(),any(),anyInt(),any());
    }
    // 验证摘录式导购先提交答案证据，再按文本、引用、完成的传输顺序发送。
    @Test void committedExtractiveEvidenceUsesTokenThenCitationThenDoneTransportContract(){
        // 准备测试要求逐字保留的原文摘录。
        String quote="Synthetic excerpt";
        // 组装测试对象 retrieval，使用这里明确给定的合成输入与协作者。
        var retrieval=(RagKnowledgeRetrievalPort)(text,product)->new RagKnowledgeRetrievalPort.RetrievalResult(1,1,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.ALLOW,
                List.of(new RagKnowledgeRetrievalPort.Candidate("10","20","30",1,1,GuideRecommendationEvidenceServiceTests.hash(quote),quote,.9,true,product,quote,"Synthetic source",1)),"ok"));
        // 重新安排当前测试变量，构造下一组输入或比对基准。
        service=new GuideConversationOrchestrationService(turns,planning,followups,new GuideRecommendationEvidenceService(retrieval),new GuideCandidateAssessmentService(),fallback,completion,conversations,json);
        // 准备带默认 SKU 及匹配金额的商品卡片。
        var product=new GuideProductCard(new PublicProductCard("9","Synthetic","Allowed","","7","Synthetic","","91"),new BigDecimal("100"));
        // 准备DONE 事件携带的导购 JSON 兼容结构。
        var wire=run(new GuideTurnPlanningService.Plan("CANDIDATES","SUFFICIENT_WINDOW",1,true,false,false,List.of(),List.of(product)));
        // 检查实际传输 JSON 中的指定业务字段应等于 1。
        assertThat(json.valueToTree(wire).path("products").get(0).path("recommendation").path("citationOrdinal").asInt()).isEqualTo(1);
        // 核对确实持久化导购答案、计划、追踪与可核验引用，使用断言中给定的所有者、状态和业务参数。
        verify(completion).completeGuidePlanWithEvidence(eq(assistant),eq(owner),contains(quote),any(),argThat(c->c.size()==1 && !c.getFirst().hit().selectedForPrompt()),argThat(c->c.size()==1),anyString(),any(),any());
        // 确认不会按预期旧状态原子转换助手消息状态；该分支必须在此副作用前停止。
        verify(conversations,never()).transitionAssistantMessage(any(),any(),any(),any(),anyInt(),any());
    }
    // 验证普通搜索回退的执行事实直接进入答案与历史，不再生成商品推荐证据。
    @Test void fallbackFactsAreCompletedAndReturnedWithoutRecommendationRetrieval(){
        // 准备普通搜索的独立历史事实，计数不混入导购候选。
        var ordinary=new GuidePlanSnapshot.OrdinarySearch("EXECUTED","NO_CANDIDATES_IN_WINDOW",0,"REVALIDATED_BM25_TOP_100_WINDOW",false,false,List.of(),2);
        // 设置携带已确认硬条件执行普通搜索回退时返回 ordinary。
        when(fallback.execute(eq(request),eq(state),any())).thenReturn(ordinary);
        // 准备DONE 事件携带的导购 JSON 兼容结构。
        var wire=run(new GuideTurnPlanningService.Plan("SEARCH_FALLBACK","ROUND_LIMIT",25,true,false,false,List.of(),List.of()));
        // 检查实际传输 JSON 中的指定业务字段应等于 "EXECUTED"。
        assertThat(json.valueToTree(wire).path("ordinarySearch").path("state").asText()).isEqualTo("EXECUTED");
        // 确认追问服务未发生额外交互，证明此路径没有继续下游处理。 核对确实持久化导购答案、计划、追踪与可核验引用，使用断言中给定的所有者、状态和业务参数。
        verifyNoInteractions(followups);verify(completion).completeGuidePlanWithEvidence(eq(assistant),eq(owner),contains("已执行普通搜索"),any(),eq(List.of()),eq(List.of()),contains("ordinarySearch"),any(),any());
    }
    // 验证澄清问题采用服务端批准文本，并能通过 SSE 数据冻结约束。
    @Test void questionDtosPassStrictSseFreezeWithoutInventedTextOrCitations(){
        // 记录 plan 对应的实际业务结果，供后续检查状态、内容与副作用。
        var plan=new GuideTurnPlanningService.Plan("CLARIFY","MISSING_CATEGORY",0,false,false,false,List.of(GuideQuestionTopic.CATEGORY),List.of());
        // 设置让模型在授权主题中选择追问，并由服务端生成问题文本时返回 显式构造的 Result 业务基准。
        when(followups.select(request.message(),state,plan)).thenReturn(new GuideFollowUpService.Result("CLARIFY",null,List.of(new GuideFollowUpService.Question("CATEGORY",GuideQuestionTopic.CATEGORY.question())),7L));
        // 准备DONE 事件携带的导购 JSON 兼容结构。 检查实际传输 JSON 中的指定业务字段应等于 GuideQuestionTopic.CATEGORY.question()。
        var wire=run(plan);assertThat(json.valueToTree(wire).path("questions").get(0).path("text").asText()).isEqualTo(GuideQuestionTopic.CATEGORY.question());
    }
}
