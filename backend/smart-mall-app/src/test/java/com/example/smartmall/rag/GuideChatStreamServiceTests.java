// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
// 引入 CorsProperties，供当前测试构造依赖、输入或读取结果。
import com.example.smartmall.bootstrap.security.CorsProperties;
// 引入被测 RAG 协作者或数据模型 ChatStreamRequest。
import com.example.smartmall.rag.api.ChatStreamRequest;
// 引入被测 RAG 协作者或数据模型 *。
import com.example.smartmall.rag.application.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入共享类型 *，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.*;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入集合或工具类型 UUID，构造有界测试输入与结果。
import java.util.UUID;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖行为或核对调用边界。
import org.mockito.ArgumentCaptor;
// 引入 HTTP 测试类型 *，验证请求、Cookie 或 SSE 响应。
import org.springframework.mock.web.*;

// 导购消息提交、生成权认领及重复请求重放入口的测试。
class GuideChatStreamServiceTests {
    // 模拟会话身份解析器，区分登录账号与游客 Cookie，隔离外部调用。
    final RagConversationOwnerResolver owners=mock(RagConversationOwnerResolver.class);
    // 模拟导购消息幂等提交服务，隔离外部调用。
    final GuideTurnCommitService commits=mock(GuideTurnCommitService.class);
    // 模拟导购轮次事务服务，校验请求、版本及生成权，隔离外部调用。
    final GuideTurnTransactionService transactions=mock(GuideTurnTransactionService.class);
    // 模拟聊天流入口，管理准入、消息保存、后台任务及历史重放，隔离外部调用。
    final RagChatStreamService streams=mock(RagChatStreamService.class);
    // 准备本类被测业务服务。
    final GuideChatStreamService service=new GuideChatStreamService(owners,new CorsProperties(List.of("http://localhost:5173")),commits,transactions,streams);
    // 准备固定时间内仍有效的合成聊天会话。
    final String session="01M5N000000000000000000000",id=UUID.randomUUID().toString(),revision=UUID.randomUUID().toString();
    // 准备具有明确消息、会话和可选导购版本的请求。
    final ChatStreamRequest request=new ChatStreamRequest(session,"Synthetic message",null,"Synthetic constraints",new ChatStreamRequest.GuideTurnRequest(id,revision));
    // 准备可设置 Origin 与 Cookie 的模拟 HTTP 请求。
    final MockHttpServletRequest http=new MockHttpServletRequest();
    // 准备业务返回值或模拟 HTTP 响应，供状态与响应头断言。
    final MockHttpServletResponse response=new MockHttpServletResponse();
    // 准备用于操作本人会话的登录用户。
    final ConversationOwner user=new ConversationOwner(7L,null);
    // 准备本次流要生成或重放的助手消息。
    final ChatMessage assistant=new ChatMessage(1,"01M5N000000000000000000001",2,1,ChatSenderType.ASSISTANT,null,"",ChatMessageStatus.PENDING,"01M5N000000000000000000002",0,null,null);

    // 验证游客缺少可信来源时不能提交导购消息或启动流。
    @Test void absentOrUntrustedGuestOriginCannotCommitMessages(){
        // 设置只解析已有的登录身份或游客 Cookie，不创建新游客凭证时返回 显式构造的 ConversationOwner 业务基准。
        when(owners.resolveExisting(http)).thenReturn(new ConversationOwner(null,new byte[32]));
        // 对列表中的每个样例重复本用例校验：游客缺少可信来源时不能提交导购消息或启动流。
        for(String origin:new String[]{null,"https://untrusted.invalid"}){
            // 为当前游客请求设置或移除 Origin，覆盖跨来源校验边界。 只在当前样例具有 Origin 时添加请求头，保留缺少来源的对照输入。
            http.removeHeader("Origin");if(origin!=null)http.addHeader("Origin",origin);
            // 验证打开当前所有者的聊天流并关联消息与后台任务必须抛出异常，且等于 ErrorCode.ACCESS_DENIED。
            assertThatThrownBy(()->service.open(request,http,response)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        }
        // 确认导购消息幂等提交服务、导购轮次事务服务、聊天流入口未发生额外交互，证明此路径没有继续下游处理。
        verifyNoInteractions(commits,transactions,streams);
    }
    // 验证已有会话的身份解析失败时不会临时创建新的游客凭证。
    @Test void missingExistingOwnerNeverMintsAGuestCredential(){
        // 使只解析已有的登录身份或游客 Cookie，不创建新游客凭证抛出本场景指定异常，观察错误传播与后续调用边界。
        when(owners.resolveExisting(http)).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Synthetic missing owner"));
        // 验证打开当前所有者的聊天流并关联消息与后台任务必须抛出异常，且异常类型为 ApiException.class。
        assertThatThrownBy(()->service.open(request,http,response)).isInstanceOf(ApiException.class);
        // 确认不会解析登录主体或按需创建合法游客 Cookie 身份；该分支必须在此副作用前停止。 确认导购消息幂等提交服务、导购轮次事务服务、聊天流入口未发生额外交互，证明此路径没有继续下游处理。
        verify(owners,never()).resolve(any(),any());verifyNoInteractions(commits,transactions,streams);
    }
    // 验证首次取得生成权后使用已提交消息启动流，并把当前状态复核回调传给工作线程。
    @Test void uniqueClaimStartsExistingMessageAndPassesCurrentStateFence(){
        // 设置只解析已有的登录身份或游客 Cookie，不创建新游客凭证时返回 user。
        when(owners.resolveExisting(http)).thenReturn(user);
        // 设置检查请求与状态版本并认领导购生成权时返回 显式构造的 GenerationStart 业务基准。
        when(transactions.claimGeneration(session,user,id)).thenReturn(new GuideTurnTransactionService.GenerationStart(assistant,true));
        // 打开当前所有者的聊天流并关联消息与后台任务。
        service.open(request,http,response);
        // 核对确实幂等提交本轮用户消息与待生成助手消息，使用断言中给定的所有者、状态和业务参数。
        verify(commits).commitChat(session,user,id,revision,request.message(),null,"Synthetic constraints");
        // 捕获生成前复核回调，证明后台仍检查最新状态。 核对确实使用已准入消息启动 SSE 生成并绑定持续复核回调，使用断言中给定的所有者、状态和业务参数。
        var fence=ArgumentCaptor.forClass(Runnable.class);verify(streams).openAdmitted(eq(request),eq(user),eq(assistant),fence.capture());
        // 执行已经捕获的复核回调，验证后台生成期间仍会检查当前状态。 核对确实复核生成期间的归属、授权及导购状态屏障，使用断言中给定的所有者、状态和业务参数。
        fence.getValue().run();verify(transactions).checkGeneration(assistant,user,id);
        // 检查实际写入的 HTTP 响应头应等于 "no-store"。
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        // 检查实际写入的 HTTP 响应头应等于 assistant.messageNo()。
        assertThat(response.getHeader("X-Assistant-Message-Id")).isEqualTo(assistant.messageNo());
    }
    // 验证同一导购请求已经被认领时只重放原流，不创建第二个生成任务。
    @Test void existingClaimReplaysWithoutStartingAnotherWorker(){
        // 设置只解析已有的登录身份或游客 Cookie，不创建新游客凭证时返回 user。
        when(owners.resolveExisting(http)).thenReturn(user);
        // 设置检查请求与状态版本并认领导购生成权时返回 显式构造的 GenerationStart 业务基准。
        when(transactions.claimGeneration(session,user,id)).thenReturn(new GuideTurnTransactionService.GenerationStart(assistant,false));
        // 打开当前所有者的聊天流并关联消息与后台任务。
        service.open(request,http,response);
        // 核对确实使用已确认归属的追踪编号重放原生成流，使用断言中给定的所有者、状态和业务参数。
        verify(streams).replayAdmitted(assistant.traceId(),user);
        // 确认不会使用已准入消息启动 SSE 生成并绑定持续复核回调；该分支必须在此副作用前停止。
        verify(streams,never()).openAdmitted(any(),any(),any(),any());
    }
}
