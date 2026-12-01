// 声明 com.example.smartmall.bootstrap 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap;

// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.*;
// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.*;
// 引入 *，用于项目内模块类型。
import com.example.smartmall.rag.api.*;
// 引入 *，用于项目内模块类型。
import com.example.smartmall.rag.application.*;
// 引入 ConversationOwner，用于项目内模块类型。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入 CorsProperties，用于项目内模块类型。
import com.example.smartmall.bootstrap.security.CorsProperties;
// 引入 AssistantEntryGate，用于项目内模块类型。
import com.example.smartmall.shared.model.AssistantEntryGate;
// 引入 *，用于项目内模块类型。
import com.example.smartmall.shared.error.*;
// 引入 ObjectMapper，用于JSON 序列化与读取。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 *，用于HTTP 过滤器与响应接口。
import jakarta.servlet.http.*;
// 引入 *，用于集合、空值包装或通用工具。
import java.util.*;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 SseEmitter，用于Spring 框架组件与集成接口。
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

// 验证 AssistantEntryControllerGate 的实现、边界和失败处理；下方用例给出具体场景。
class AssistantEntryControllerGateTests {
    // 初始化streams（RagChatStreamService），保存当前对象需要的状态。
    final RagChatStreamService streams=mock(RagChatStreamService.class);
    // 初始化guides（GuideChatStreamService），保存当前对象需要的状态。
    final GuideChatStreamService guides=mock(GuideChatStreamService.class);
    // 初始化owners（RagConversationOwnerResolver），保存当前对象需要的状态。
    final RagConversationOwnerResolver owners=mock(RagConversationOwnerResolver.class);
    // 初始化entries（AssistantEntryGate），保存当前对象需要的状态。
    final AssistantEntryGate entries=mock(AssistantEntryGate.class);
    // 初始化HTTP请求（HttpServletRequest），保存当前对象需要的状态。
    final HttpServletRequest request=mock(HttpServletRequest.class);
    // 初始化HTTP响应（HttpServletResponse），保存当前对象需要的状态。
    final HttpServletResponse response=mock(HttpServletResponse.class);
    // 初始化proposals（GuideProposalService），保存当前对象需要的状态。
    final GuideProposalService proposals=mock(GuideProposalService.class);
    // 初始化transactions（GuideProposalTransactionService），保存当前对象需要的状态。
    final GuideProposalTransactionService transactions=mock(GuideProposalTransactionService.class);
    // 初始化user（ConversationOwner），保存当前对象需要的状态。
    final ConversationOwner user=new ConversationOwner(7L,null);
    // 标记一个由 JUnit 执行的测试场景。
    @Test void normalAndGuideUseSeparateGateKinds(){var c=new RagChatController(streams,owners,guides,entries);var normal=new ChatStreamRequest("s","synthetic",null,null);var guide=new ChatStreamRequest("s","synthetic",null,null,new ChatStreamRequest.GuideTurnRequest("r","v"));c.stream(normal,request,response);c.stream(guide,request,response);var order=inOrder(entries,streams,guides);order.verify(entries).check(false);order.verify(streams).open(normal,request,response);order.verify(entries).check(true);order.verify(guides).open(guide,request,response);}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void disabledPostDoesNotEnterEitherStreamService(){doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"disabled")).when(entries).check(false);var c=new RagChatController(streams,owners,guides,entries);assertThatThrownBy(()->c.stream(new ChatStreamRequest("s","synthetic",null,null),request,response)).isInstanceOf(ApiException.class);verifyNoInteractions(streams,guides,owners);}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void getReplayDoesNotCheckSwitches(){var c=new RagChatController(streams,owners,guides,entries);when(owners.resolveExisting(request)).thenReturn(user);c.replay("trace",null,request);verify(streams).replay("trace",null,user);verifyNoInteractions(entries);}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void proposalAndConfirmationCheckBeforeMutation(){when(owners.resolveExisting(request)).thenReturn(user);var c=new RagGuideProposalController(proposals,transactions,owners,new CorsProperties(List.of("http://localhost:5173")),entries);doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"disabled")).when(entries).check(true);assertThatThrownBy(()->c.preview("s",new RagGuideProposalController.PreviewRequest(null,"synthetic",null),request)).isInstanceOf(ApiException.class);assertThatThrownBy(()->c.confirm("s",new RagGuideProposalController.ConfirmRequest("p","r",new ObjectMapper().getNodeFactory().booleanNode(true)),request)).isInstanceOf(ApiException.class);verifyNoInteractions(proposals,transactions);}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void guestOriginStillCheckedBeforeProposalGate(){when(owners.resolveExisting(request)).thenReturn(new ConversationOwner(null,new byte[32]));var c=new RagGuideProposalController(proposals,transactions,owners,new CorsProperties(List.of("http://localhost:5173")),entries);assertThatThrownBy(()->c.preview("s",new RagGuideProposalController.PreviewRequest(null,"synthetic",null),request)).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED);verifyNoInteractions(entries,proposals,transactions);}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void legacyExplicitControllerConstructorPreservesOldBehavior(){new RagChatController(streams,owners,guides).stream(new ChatStreamRequest("s","synthetic",null,null),request,response);verify(streams).open(any(),eq(request),eq(response));}
}
