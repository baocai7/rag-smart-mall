// 声明 com.example.smartmall.bootstrap 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap;

// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.*;
// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.*;
// 引入 *，用于项目内模块类型。
import com.example.smartmall.rag.infrastructure.*;
// 引入 ChatClient，用于项目内模块类型。
import com.example.smartmall.rag.domain.ChatClient;
// 引入 *，用于项目内模块类型。
import com.example.smartmall.shared.error.*;
// 引入 *，用于项目内模块类型。
import com.example.smartmall.shared.model.*;
// 引入 ObjectMapper，用于JSON 序列化与读取。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 *，用于URI 或 HTTP 通信。
import java.net.http.*;
// 引入 Duration，用于时间表示与可替换时钟。
import java.time.Duration;
// 引入 *，用于集合、空值包装或通用工具。
import java.util.*;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 ArgumentCaptor，用于模拟依赖与调用验证。
import org.mockito.ArgumentCaptor;

// 验证 DynamicChatRequestTimeout 的实现、边界和失败处理；下方用例给出具体场景。
class DynamicChatRequestTimeoutTests {
    // 初始化HTTP安全配置器（HttpClient），保存当前对象需要的状态。
    final HttpClient http=mock(HttpClient.class);
    // 初始化budget（ModelCallBudget），保存当前对象需要的状态。
    final ModelCallBudget budget=mock(ModelCallBudget.class);
    // 初始化timeouts（ChatRequestTimeoutProvider），保存当前对象需要的状态。
    final ChatRequestTimeoutProvider timeouts=mock(ChatRequestTimeoutProvider.class);
    // 初始化配置属性（ChatProperties），保存当前对象需要的状态。
    final ChatProperties properties=new ChatProperties("https://synthetic.invalid/v1","synthetic-placeholder","synthetic-model",Duration.ofMillis(1500),0,64,0);
    // 初始化HTTP请求（ChatClient.ChatRequest），保存当前对象需要的状态。
    final ChatClient.ChatRequest request=new ChatClient.ChatRequest(List.of(new ChatClient.Message("user","synthetic")),64,0);
    // 抑制声明范围内指定类型的编译警告。
    @SuppressWarnings("unchecked")
    // 构造聊天模型完整回答的合成 HTTP 响应。
    void completionResponse()throws Exception {HttpResponse<String> r=mock(HttpResponse.class);when(r.statusCode()).thenReturn(200);when(r.body()).thenReturn("{\"choices\":[{\"message\":{\"content\":\"synthetic\"},\"finish_reason\":\"stop\"}]}");when(http.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(r);}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void eachCompleteAttemptReadsNewTimeout()throws Exception{completionResponse();when(timeouts.current()).thenReturn(Duration.ofSeconds(3),Duration.ofSeconds(7));var client=new OpenAiCompatibleChatClient(properties,new ObjectMapper(),http,budget,timeouts);client.complete(request);client.complete(request);var capture=ArgumentCaptor.forClass(HttpRequest.class);verify(http,times(2)).send(capture.capture(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());assertThat(capture.getAllValues()).extracting(r->r.timeout().orElseThrow()).containsExactly(Duration.ofSeconds(3),Duration.ofSeconds(7));verify(budget,times(2)).consume(ModelCallBudget.Kind.CHAT);}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void invalidSettingsDoNotChargeBudgetOrReachTransport(){when(timeouts.current()).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic"));assertThatThrownBy(()->new OpenAiCompatibleChatClient(properties,new ObjectMapper(),http,budget,timeouts).complete(request)).isInstanceOf(ApiException.class);verifyNoInteractions(http,budget);}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void legacyExplicitTransportConstructorPreservesDeploymentTimeout()throws Exception{completionResponse();new OpenAiCompatibleChatClient(properties,new ObjectMapper(),http,budget).complete(request);var capture=ArgumentCaptor.forClass(HttpRequest.class);verify(http).send(capture.capture(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());assertThat(capture.getValue().timeout()).contains(Duration.ofMillis(1500));}
    // 标记一个由 JUnit 执行的测试场景。
    @Test @SuppressWarnings("unchecked") void streamBuildsRequestWithDynamicTimeout()throws Exception{HttpResponse<java.io.InputStream> r=mock(HttpResponse.class);when(r.statusCode()).thenReturn(200);when(r.body()).thenReturn(new java.io.ByteArrayInputStream("data: [DONE]\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8)));when(http.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<java.io.InputStream>>any())).thenReturn(r);when(timeouts.current()).thenReturn(Duration.ofSeconds(4));new OpenAiCompatibleChatClient(properties,new ObjectMapper(),http,budget,timeouts).stream(request,d->{});var capture=ArgumentCaptor.forClass(HttpRequest.class);verify(http).send(capture.capture(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<java.io.InputStream>>any());assertThat(capture.getValue().timeout()).contains(Duration.ofSeconds(4));}
}
