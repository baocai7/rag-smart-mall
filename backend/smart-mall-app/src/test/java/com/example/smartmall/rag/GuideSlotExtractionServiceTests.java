// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
// 引入 *，供当前测试构造依赖、输入或读取结果。
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
// 引入被测 RAG 协作者或数据模型 *。
import com.example.smartmall.rag.application.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入共享类型 ApiException，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ApiException;
// 引入共享类型 RateLimitException，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.RateLimitException;
// 引入 JSON 类型 ObjectMapper，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入集合或工具类型 Optional，构造有界测试输入与结果。
import java.util.Optional;
// 引入 JUnit 的 *，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.*;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖行为或核对调用边界。
import org.mockito.ArgumentCaptor;

// 模型槽位提取的提示词、原文依据和失败回退测试。
class GuideSlotExtractionServiceTests {
    // 模拟聊天模型端口，测试中模拟普通完成及流式输出，隔离外部调用。
    final ChatClient chat=mock(ChatClient.class);
    // 模拟已批准槽位提取提示词提供器，隔离外部调用。
    final GuideSlotPromptProvider prompts=mock(GuideSlotPromptProvider.class);
    // 创建 JSON 编解码器，验证真实序列化结果而非手写替代结构。
    final ObjectMapper mapper=new ObjectMapper();
    // 创建模型槽位提取服务，要求活动提示词与原文依据，注入当前测试的模拟协作者。
    final GuideSlotExtractionService service=new GuideSlotExtractionService(chat,prompts,new GuideSlotProposalParser(mapper),mapper);
    // 准备已批准的活动提示词版本，让测试只关注提取或追问本身。
    @BeforeEach void active(){when(prompts.active()).thenReturn(Optional.of(new GuideSlotPromptProvider.Prompt(10,2,"Approved synthetic extraction")));}
    // 按传入文本 text 和结束标记 finish 构造模型完成结果。 参数：text 表示当前查询或用户明确表达的原文；finish 表示模型返回的完成标记，区分完整与截断响应。
    ChatClient.ChatCompletion completion(String text,String finish){return new ChatClient.ChatCompletion(text,finish,ChatClient.Usage.empty());}
    // 验证活动提示词与当前消息共同产生带提示词版本和原文依据的槽位提案。
    @Test void activePromptAndCurrentMessageProduceVersionedQuotedProposal()throws Exception{
        // 设置调用模拟聊天模型普通完成接口时返回 completion(VALID,"stop")。 保存 result：按活动提示词提取本次用户明确表达的槽位，供后续比较真实结果。
        when(chat.complete(any())).thenReturn(completion(VALID,"stop"));var result=service.extract(MESSAGE);
        // 检查导购分支决策应等于 "PROPOSED"。 检查活动提示词记录编号应等于 10L。 检查活动提示词版本号应等于 2。
        assertThat(result.outcome()).isEqualTo("PROPOSED");assertThat(result.promptVersionId()).isEqualTo(10L);assertThat(result.promptVersion()).isEqualTo(2);
        // 捕获真实发给模型的请求参数。 核对确实调用模拟聊天模型普通完成接口，使用断言中给定的所有者、状态和业务参数。 准备具有明确消息、会话和可选导购版本的请求。
        var captured=ArgumentCaptor.forClass(ChatClient.ChatRequest.class);verify(chat).complete(captured.capture());var request=captured.getValue();
        // 检查发送给模型的角色分区消息应逐项且按顺序等于 "system","user"。
        assertThat(request.messages()).extracting(ChatClient.Message::role).containsExactly("system","user");
        // 检查发送给模型的角色分区消息应等于 MESSAGE。
        assertThat(mapper.readTree(request.messages().get(1).content()).path("message").asText()).isEqualTo(MESSAGE);
        // 检查模型采样温度应为零。 检查本次模型输出 token 上限应等于 2048。
        assertThat(request.temperature()).isZero();assertThat(request.maxTokens()).isEqualTo(2048);
        // 检查result.proposal().category().value()应等于 "耳机"。
        assertThat(result.proposal().category().value()).isEqualTo("耳机");
    }
    // 验证提示词缺失或读取失败时不调用模型。
    @Test void missingOrFailedPromptBlocksModelCalls(){
        // 设置读取当前已批准的槽位提取提示词时返回空值，模拟身份、会话或活动提示词缺失。 检查固定的业务原因码应等于 "PROMPT_UNAVAILABLE"。
        when(prompts.active()).thenReturn(Optional.empty());assertThat(service.extract(MESSAGE).reason()).isEqualTo("PROMPT_UNAVAILABLE");
        // 使读取当前已批准的槽位提取提示词抛出本场景指定异常，观察错误传播与后续调用边界。
        when(prompts.active()).thenThrow(new IllegalStateException("synthetic private JDBC detail"));
        // 检查固定的业务原因码应等于 "PROMPT_UNAVAILABLE"。 确认聊天模型端口未发生额外交互，证明此路径没有继续下游处理。
        assertThat(service.extract(MESSAGE).reason()).isEqualTo("PROMPT_UNAVAILABLE");verifyNoInteractions(chat);
    }
    // 验证供应商额度与模型故障分别返回固定回退原因，且不泄露内部细节。
    @Test void quotaAndProviderFailuresGiveSanitizedSearchFallbackDecisions(){
        // 使调用模拟聊天模型普通完成接口抛出本场景指定异常，观察错误传播与后续调用边界。 保存 quota：按活动提示词提取本次用户明确表达的槽位，供后续比较真实结果。
        when(chat.complete(any())).thenThrow(new ChatProviderQuotaExhaustedException());var quota=service.extract(MESSAGE);
        // 检查导购分支决策应等于 "SEARCH_FALLBACK"。 检查固定的业务原因码应等于 "MODEL_QUOTA_EXHAUSTED"。 检查quota.proposal()应为空。
        assertThat(quota.outcome()).isEqualTo("SEARCH_FALLBACK");assertThat(quota.reason()).isEqualTo("MODEL_QUOTA_EXHAUSTED");assertThat(quota.proposal()).isNull();
        // 使调用模拟聊天模型普通完成接口抛出本场景指定异常，观察错误传播与后续调用边界。
        doThrow(new IllegalStateException("synthetic provider secret")).when(chat).complete(any());
        // 检查固定的业务原因码应等于 "MODEL_UNAVAILABLE"。
        assertThat(service.extract(MESSAGE).reason()).isEqualTo("MODEL_UNAVAILABLE");
    }
    // 验证模型虚构数值、未完整结束或没有明确偏好时不能应用任何部分槽位。
    @Test void malformedPartialOrEmptyCompletionNeverAppliesPartialPreferences(){
        // 设置调用模拟聊天模型普通完成接口时返回 completion(VALID.replace("\"min\":80","\"min\":1"),"stop")。
        when(chat.complete(any())).thenReturn(completion(VALID.replace("\"min\":80","\"min\":1"),"stop"));
        // 检查固定的业务原因码应等于 "INVALID_OUTPUT"。 检查按活动提示词提取本次用户明确表达的槽位后的结果应为空。
        assertThat(service.extract(MESSAGE).reason()).isEqualTo("INVALID_OUTPUT");assertThat(service.extract(MESSAGE).proposal()).isNull();
        // 设置调用模拟聊天模型普通完成接口时返回 completion(VALID,"length")。 检查固定的业务原因码应等于 "INCOMPLETE_OUTPUT"。
        when(chat.complete(any())).thenReturn(completion(VALID,"length"));assertThat(service.extract(MESSAGE).reason()).isEqualTo("INCOMPLETE_OUTPUT");
        // 设置调用模拟聊天模型普通完成接口时返回 completion(EMPTY,"stop")。 检查固定的业务原因码应等于 "NO_EXPLICIT_SLOTS"。
        when(chat.complete(any())).thenReturn(completion(EMPTY,"stop"));assertThat(service.extract("你好").reason()).isEqualTo("NO_EXPLICIT_SLOTS");
    }
    // 验证空白及超长消息在读取提示词与调用模型前被拒绝。
    @Test void invalidInputIsRejectedBeforePromptOrProviderAccess(){
        // 验证按活动提示词提取本次用户明确表达的槽位必须抛出异常，且异常类型为 ApiException.class。
        assertThatThrownBy(()->service.extract(" ")).isInstanceOf(ApiException.class);
        // 验证按活动提示词提取本次用户明确表达的槽位必须抛出异常，且异常类型为 ApiException.class。
        assertThatThrownBy(()->service.extract("x".repeat(2001))).isInstanceOf(ApiException.class);
        // 确认聊天模型端口未发生额外交互，证明此路径没有继续下游处理。 确认不会读取当前已批准的槽位提取提示词；该分支必须在此副作用前停止。
        verifyNoInteractions(chat);verify(prompts,never()).active();
    }
    // 验证每日预算限流保持原异常与重试等待时间。
    @Test void dailyBudgetLimitPreservesRateLimitAndRetryAfter(){
        // 准备带原始重试秒数的日模型限流异常。 使调用模拟聊天模型普通完成接口抛出本场景指定异常，观察错误传播与后续调用边界。
        var limit=new RateLimitException(60);when(chat.complete(any())).thenThrow(limit);
        // 验证按活动提示词提取本次用户明确表达的槽位必须抛出异常，且与同一预期实例一致。
        assertThatThrownBy(()->service.extract(MESSAGE)).isSameAs(limit);
        // 检查限流异常原有的重试等待秒数应等于 60。
        assertThat(limit.retryAfterSeconds()).isEqualTo(60);
    }
}
