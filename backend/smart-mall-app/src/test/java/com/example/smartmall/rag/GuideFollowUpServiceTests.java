// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
// 引入被测 RAG 协作者或数据模型 *。
import com.example.smartmall.rag.application.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入共享类型 RateLimitException，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.RateLimitException;
// 引入 JSON 类型 ObjectMapper，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入 JUnit 的 *，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.*;

// 模型追问主题白名单和服务端问题文本生成测试。
class GuideFollowUpServiceTests {
    // 模拟已批准追问提示词提供器，隔离外部调用。
    final GuideFollowUpPromptProvider prompts=mock(GuideFollowUpPromptProvider.class);
    // 模拟聊天模型端口，测试中模拟普通完成及流式输出，隔离外部调用。
    final ChatClient chat=mock(ChatClient.class);
    // 创建追问服务，只让模型选择授权主题并由服务端渲染问题，注入当前测试的模拟协作者。
    final GuideFollowUpService service=new GuideFollowUpService(prompts,chat,new ObjectMapper());
    // 准备当前导购状态或用于观察消息转换的共享状态。
    final GuideStateSnapshot state=new GuideStateSnapshot(UUID.randomUUID().toString(),1,GuideSlots.empty(),true);
    // 记录 plan 对应的实际业务结果，供后续检查状态、内容与副作用。
    final GuideTurnPlanningService.Plan plan=new GuideTurnPlanningService.Plan("CLARIFY","MISSING_PREFERENCES",0,false,false,false,
            List.of(GuideQuestionTopic.CATEGORY,GuideQuestionTopic.BUDGET),List.of());
    // 准备已批准的活动提示词版本，让测试只关注提取或追问本身。
    @BeforeEach void active(){when(prompts.active()).thenReturn(Optional.of(new GuideSlotPromptProvider.Prompt(7,2,"Approved follow-up")));}
    // 把参数 body 与 finish 作为模拟模型的正文和结束原因。 参数：body 表示模拟模型或 HTTP 返回的原始正文；finish 表示模型返回的完成标记，区分完整与截断响应。
    void output(String body,String finish){when(chat.complete(any())).thenReturn(new ChatClient.ChatCompletion(body,finish,null));}
    // 验证模型只选择允许追问的主题，实际问题文字由服务端模板生成。
    @Test void modelSelectsOnlyAuthorizedTopicsAndServerRendersTheQuestionText(){
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 保存 result：让模型在授权主题中选择追问，并由服务端生成问题文本，供后续比较真实结果。
        output("{\"topics\":[\"CATEGORY\",\"BUDGET\"]}","stop");var result=service.select("推荐",state,plan);
        // 检查导购分支决策应等于 "CLARIFY"。 检查服务端批准文本组成的追问列表应数量为 2。
        assertThat(result.outcome()).isEqualTo("CLARIFY");assertThat(result.questions()).hasSize(2);
        // 检查服务端批准文本组成的追问列表中的生成或渲染的文本应等于 GuideQuestionTopic.CATEGORY.question()。 检查活动提示词记录编号应等于 7。
        assertThat(result.questions().getFirst().text()).isEqualTo(GuideQuestionTopic.CATEGORY.question());assertThat(result.promptVersionId()).isEqualTo(7);
    }
    // 验证非法 JSON、重复或未授权主题及未完整结束的响应都不能生成追问。
    @Test void malformedPartialOrUnauthorizedOutputNeverProducesQuestions(){
        // 对列表中的每个样例重复本用例校验：非法 JSON、重复或未授权主题及未完整结束的响应都不能生成追问。
        for(String value:List.of("{broken","{\"topics\":[]}","{\"topics\":[\"SPECS\"]}","{\"topics\":[\"BUDGET\",\"BUDGET\"]}",
                "{\"topics\":[\"CATEGORY\"],\"text\":\"invented\"}","{\"topics\":[\"CATEGORY\"],\"topics\":[\"BUDGET\"]}","{\"topics\":[\"CATEGORY\"]} {}")){
            // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 保存 result：让模型在授权主题中选择追问，并由服务端生成问题文本，供后续比较真实结果。 检查固定的业务原因码应等于 "INVALID_OUTPUT"。 检查服务端批准文本组成的追问列表应为空集合。
            output(value,"stop");var result=service.select("推荐",state,plan);assertThat(result.reason()).as(value).isEqualTo("INVALID_OUTPUT");assertThat(result.questions()).isEmpty();
        }
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 检查固定的业务原因码应等于 "INCOMPLETE_OUTPUT"。
        output("{\"topics\":[\"CATEGORY\"]}","length");assertThat(service.select("推荐",state,plan).reason()).isEqualTo("INCOMPLETE_OUTPUT");
    }
    // 验证缺少活动提示词时不调用模型，供应商额度异常被转换为固定回退原因。
    @Test void unavailablePromptStopsBeforeModelAndQuotaIsSanitized(){
        // 设置读取当前已批准的追问主题提示词时返回空值，模拟身份、会话或活动提示词缺失。 检查固定的业务原因码应等于 "PROMPT_UNAVAILABLE"。 确认聊天模型端口未发生额外交互，证明此路径没有继续下游处理。
        when(prompts.active()).thenReturn(Optional.empty());assertThat(service.select("推荐",state,plan).reason()).isEqualTo("PROMPT_UNAVAILABLE");verifyNoInteractions(chat);
        // 设置读取当前已批准的追问主题提示词时返回 Optional.of(new GuideSlotPromptProvider.Prompt(7,2,"Approved"))。
        when(prompts.active()).thenReturn(Optional.of(new GuideSlotPromptProvider.Prompt(7,2,"Approved")));
        // 使调用模拟聊天模型普通完成接口抛出本场景指定异常，观察错误传播与后续调用边界。 检查固定的业务原因码应等于 "MODEL_QUOTA_EXHAUSTED"。
        when(chat.complete(any())).thenThrow(new ChatProviderQuotaExhaustedException());assertThat(service.select("推荐",state,plan).reason()).isEqualTo("MODEL_QUOTA_EXHAUSTED");
    }
    // 验证每日模型调用上限异常继续保持限流语义，不被改写为普通回退。
    @Test void dailyBudgetFailureKeepsItsRateLimitSignal(){
        // 准备带原始重试秒数的日模型限流异常。 使调用模拟聊天模型普通完成接口抛出本场景指定异常，观察错误传播与后续调用边界。
        var limit=new RateLimitException(60);when(chat.complete(any())).thenThrow(limit);
        // 验证让模型在授权主题中选择追问，并由服务端生成问题文本必须抛出异常，且与同一预期实例一致。
        assertThatThrownBy(()->service.select("推荐",state,plan)).isSameAs(limit);
    }
}
