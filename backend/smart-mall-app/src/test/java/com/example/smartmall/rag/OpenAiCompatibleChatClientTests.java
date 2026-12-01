// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertEquals 断言能力，用于比较业务结果与预期。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 assertFalse 断言能力，用于比较业务结果与预期。
import static org.junit.jupiter.api.Assertions.assertFalse;
// 引入 assertThrows 断言能力，用于比较业务结果与预期。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 assertTrue 断言能力，用于比较业务结果与预期。
import static org.junit.jupiter.api.Assertions.assertTrue;
// 引入 Mockito 的 any，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 doReturn，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.doReturn;
// 引入 Mockito 的 mock，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 times，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.times;
// 引入 Mockito 的 verify，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 verifyNoInteractions，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 Mockito 的 when，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.when;

// 引入被测 RAG 协作者或数据模型 ChatClient。
import com.example.smartmall.rag.domain.ChatClient;
// 引入被测 RAG 协作者或数据模型 ChatProviderQuotaExhaustedException。
import com.example.smartmall.rag.domain.ChatProviderQuotaExhaustedException;
// 引入被测 RAG 协作者或数据模型 ChatProviderUnavailableException。
import com.example.smartmall.rag.domain.ChatProviderUnavailableException;
// 引入被测 RAG 协作者或数据模型 ChatProperties。
import com.example.smartmall.rag.infrastructure.ChatProperties;
// 引入被测 RAG 协作者或数据模型 OpenAiCompatibleChatClient。
import com.example.smartmall.rag.infrastructure.OpenAiCompatibleChatClient;
// 引入 JSON 类型 JsonNode，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 JSON 类型 ObjectMapper，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 IOException，供当前测试构造依赖、输入或读取结果。
import java.io.IOException;
// 引入 HttpClient，供当前测试构造依赖、输入或读取结果。
import java.net.http.HttpClient;
// 引入 HttpRequest，供当前测试构造依赖、输入或读取结果。
import java.net.http.HttpRequest;
// 引入 HttpResponse，供当前测试构造依赖、输入或读取结果。
import java.net.http.HttpResponse;
// 引入 HttpTimeoutException，供当前测试构造依赖、输入或读取结果。
import java.net.http.HttpTimeoutException;
// 引入时间类型 Duration，固定测试时钟或计算超时边界。
import java.time.Duration;
// 引入集合或工具类型 ArrayList，构造有界测试输入与结果。
import java.util.ArrayList;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入集合或工具类型 Stream，构造有界测试输入与结果。
import java.util.stream.Stream;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 JUnit 的 ParameterizedTest，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 JUnit 的 ValueSource，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖行为或核对调用边界。
import org.mockito.ArgumentCaptor;

// 兼容聊天接口请求、流解析、重试、额度与脱敏测试；使用模拟传输。
class OpenAiCompatibleChatClientTests {

    // 固定HTTP 适配器测试专用占位认证字符串，不连接真实供应商。
    private static final String KEY = "chat-adapter-test-placeholder";
    // 创建 JSON 编解码器，验证真实序列化结果而非手写替代结构。
    private final ObjectMapper mapper = new ObjectMapper();
    // 模拟HTTP 传输模拟器，不访问真实聊天供应商，隔离外部调用。
    private final HttpClient transport = mock(HttpClient.class);
    // 准备具有明确消息、会话和可选导购版本的请求。
    private final ChatClient.ChatRequest request = new ChatClient.ChatRequest(
            List.of(new ChatClient.Message("system", "只回答事实"),
                    new ChatClient.Message("user", "推荐一个商品")), 64, 0);

    @Test
    // 验证兼容接口请求路径、认证头和模型参数正确，并解析答案、结束原因及 token 用量。
    void sendsSafeCompletionPayloadAndParsesUsage() throws Exception {
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        respond(200, "{\"choices\":[{\"message\":{\"content\":\"回答\"},"
                + "\"finish_reason\":\"stop\"}],\"usage\":{\"prompt_tokens\":3,"
                + "\"completion_tokens\":2,\"total_tokens\":5}}");

        // 准备答案完成协作者或捕获的 SSE 完成回调。
        ChatClient.ChatCompletion completion = client("https://provider.example/v1", 0).complete(request);

        // 将实际结果与明确给定的预期值比较："回答", completion.text()。
        assertEquals("回答", completion.text());
        // 将实际结果与明确给定的预期值比较："stop", completion.finishReason()。
        assertEquals("stop", completion.finishReason());
        // 将实际结果与明确给定的预期值比较：显式构造的 Usage 业务基准。
        assertEquals(new ChatClient.Usage(3, 2, 5), completion.usage());
        // 捕获实际发往供应商的 HTTP 请求。
        ArgumentCaptor<HttpRequest> capture = ArgumentCaptor.forClass(HttpRequest.class);
        // 核对确实发送模拟 HTTP 请求或经状态校验的 SSE 事件，使用断言中给定的所有者、状态和业务参数。
        verify(transport).send(capture.capture(), any());
        // 准备捕获的实际 HTTP 请求，包括认证头、路径和 JSON 正文。
        HttpRequest sent = capture.getValue();
        // 将实际结果与明确给定的预期值比较："/v1/chat/completions", sent.uri().getPath()。
        assertEquals("/v1/chat/completions", sent.uri().getPath());
        // 将实际结果与明确给定的预期值比较："Bearer " + KEY, sent.headers().firstValue("Authorization").orElseThrow()。
        assertEquals("Bearer " + KEY, sent.headers().firstValue("Authorization").orElseThrow());
        // 准备捕获的实际模型请求正文，供路径和参数断言。
        JsonNode body = readBody(sent);
        // 将实际结果与明确给定的预期值比较："qwen-test", body.path("model").textValue()。
        assertEquals("qwen-test", body.path("model").textValue());
        // 确认被检查条件为假，防止泄露内部信息或错误进入成功状态。
        assertFalse(body.path("stream").booleanValue());
        // 将实际结果与明确给定的预期值比较：64, body.path("max_tokens").intValue()。
        assertEquals(64, body.path("max_tokens").intValue());
        // 将实际结果与明确给定的预期值比较："推荐一个商品", body.path("messages").get(1).path("content").textValue()。
        assertEquals("推荐一个商品", body.path("messages").get(1).path("content").textValue());
    }

    @Test
    // 验证只处理 SSE 的 data 行，并要求完成标记才能返回最终完成片段。
    void streamConsumesOnlySseDataAndRequiresDoneMarker() throws Exception {
        // 准备模拟行为：按指定输入返回合成业务结果，不访问真实外部服务。
        doReturn(streamResponse(200, Stream.of(
                "event: message", "data: {\"choices\":[{\"delta\":{\"content\":\"你\"}}]}",
                "data: {\"choices\":[{\"delta\":{\"content\":\"好\"},\"finish_reason\":\"stop\"}]}",
                // 准备模拟行为：发送模拟 HTTP 请求或经状态校验的 SSE 事件，不访问真实外部服务。
                "data: [DONE]"))).when(transport).send(any(), any());
        // 准备按到达顺序收集的模型流式片段。
        List<ChatClient.ChatDelta> deltas = new ArrayList<>();

        client("https://provider.example/v1", 0).stream(request, deltas::add);

        // 将实际结果与明确给定的预期值比较：List.of("你", "好", ""), deltas.stream().map(ChatClient.ChatDelta::text).toList()。
        assertEquals(List.of("你", "好", ""), deltas.stream().map(ChatClient.ChatDelta::text).toList());
        // 确认被检查条件成立，验证当前流状态或传输结果。
        assertTrue(deltas.get(2).done());
        // 核对确实发送模拟 HTTP 请求或经状态校验的 SSE 事件，使用断言中给定的所有者、状态和业务参数。
        verify(transport).send(any(), any());
    }

    @Test
    // 验证流缺少完成标记时报模型不可用，异常中不保留供应商响应内容。
    void streamWithoutDoneIsUnavailableAndDoesNotExposeBody() throws Exception {
        // 准备模拟行为：按指定输入返回合成业务结果，不访问真实外部服务。
        doReturn(streamResponse(200, Stream.of(
                "data: {\"choices\":[{\"delta\":{\"content\":\"secret-body\"}}]}")))
                // 把上述模拟返回或回调绑定到指定依赖调用。
                .when(transport).send(any(), any());
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        ChatProviderUnavailableException failure = assertThrows(ChatProviderUnavailableException.class,
                () -> client("https://provider.example/v1", 0).stream(request, delta -> { }));
        // 确认被检查条件为假，防止泄露内部信息或错误进入成功状态。
        assertFalse(failure.toString().contains("secret-body"));
    }

    // 同一业务断言针对多组故障或模式参数重复执行。
    @ParameterizedTest
    // 枚举本测试要覆盖的状态码、地址或布尔模式。
    @ValueSource(ints = {429, 500, 503})
    // 验证 429、500、503 等暂时失败按配置重试，成功后返回正常答案。 参数：status 表示模拟 HTTP 状态码或消息生成状态。
    void retriesTransientCompletionResponses(int status) throws Exception {
        // 准备模拟行为：按指定输入返回合成业务结果，不访问真实外部服务。
        doReturn(response(status, "sensitive provider details"),
                response(200, "{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}"))
                // 把上述模拟返回或回调绑定到指定依赖调用。
                .when(transport).send(any(), any());

        // 将实际结果与明确给定的预期值比较："ok", client("https://provider.example/v1", 1).complete(request).text()。
        assertEquals("ok", client("https://provider.example/v1", 1).complete(request).text());
        // 核对确实发送模拟 HTTP 请求或经状态校验的 SSE 事件，且恰好调用 2 次。
        verify(transport, times(2)).send(any(), any());
    }

    @Test
    // 验证供应商额度耗尽映射为专用异常，不重试或泄露原始响应。
    void quotaResponseIsTypedWithoutRetainingProviderBody() throws Exception {
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        respond(400, "{\"error\":{\"code\":\"AllocationQuota.FreeTierOnly\","
                + "\"message\":\"sensitive\"}}");

        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        ChatProviderQuotaExhaustedException failure = assertThrows(ChatProviderQuotaExhaustedException.class,
                () -> client("https://provider.example/v1", 2).complete(request));
        // 确认被检查条件为假，防止泄露内部信息或错误进入成功状态。
        assertFalse(failure.toString().contains("sensitive"));
        // 核对确实发送模拟 HTTP 请求或经状态校验的 SSE 事件，且恰好调用 1 次。
        verify(transport, times(1)).send(any(), any());
    }

    @Test
    // 验证 HTTP 成功但正文不合法时拒绝解析，异常不携带原始内容。
    void malformedSuccessIsRejectedWithoutRawBody() throws Exception {
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        respond(200, "invalid sensitive provider body");
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> client("https://provider.example/v1", 2).complete(request));
        // 确认被检查条件为假，防止泄露内部信息或错误进入成功状态。
        assertFalse(failure.toString().contains("sensitive"));
        // 核对确实发送模拟 HTTP 请求或经状态校验的 SSE 事件，且恰好调用 1 次。
        verify(transport, times(1)).send(any(), any());
    }

    @Test
    // 验证传输异常的重试次数有界，内部原因不会泄露给上层。
    void transportFailuresAreBoundedAndDoNotLeakCause() throws Exception {
        // 使发送模拟 HTTP 请求或经状态校验的 SSE 事件抛出本场景指定异常，观察错误传播与后续调用边界。
        when(transport.send(any(), any())).thenThrow(new IOException("sensitive transport detail"));
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> client("https://provider.example/v1", 2).complete(request));
        // 确认被检查条件为假，防止泄露内部信息或错误进入成功状态。
        assertFalse(failure.toString().contains("sensitive"));
        // 核对确实发送模拟 HTTP 请求或经状态校验的 SSE 事件，且恰好调用 3 次。
        verify(transport, times(3)).send(any(), any());
    }

    @Test
    // 验证第一次 HTTP 超时后可在配置允许的重试中恢复。
    void timeoutRetriesThenRecovers() throws Exception {
        // 使发送模拟 HTTP 请求或经状态校验的 SSE 事件抛出本场景指定异常，观察错误传播与后续调用边界。
        when(transport.send(any(), any())).thenThrow(new HttpTimeoutException("secret timeout"))
                // 在调用发生时动态计算结果，模拟权限或身份在执行期间改变。
                .thenAnswer(invocation -> response(200, "{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}"));
        // 将实际结果与明确给定的预期值比较："ok", client("https://provider.example/v1", 1).complete(request).text()。
        assertEquals("ok", client("https://provider.example/v1", 1).complete(request).text());
        // 核对确实发送模拟 HTTP 请求或经状态校验的 SSE 事件，且恰好调用 2 次。
        verify(transport, times(2)).send(any(), any());
    }

    // 同一业务断言针对多组故障或模式参数重复执行。
    @ParameterizedTest
    // 枚举本测试要覆盖的状态码、地址或布尔模式。
    @ValueSource(strings = {"http://provider.example/v1", "ftp://provider.example/v1",
            "https://user:password@provider.example/v1", "https://provider.example/v1?key=secret",
            "https://provider.example/v1#fragment", "not a URL"})
    // 验证非 HTTPS、带用户信息、查询串、片段或非法地址在发送认证头前被拒绝。 参数：baseUrl 表示待验证的供应商基础地址。
    void rejectsUnsafeBaseUrlsBeforeSendingCredentials(String baseUrl) {
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> client(baseUrl, 0).complete(request));
        // 确认被检查条件为假，防止泄露内部信息或错误进入成功状态。
        assertFalse(failure.toString().contains("password"));
        // 确认HTTP 传输模拟器未发生额外交互，证明此路径没有继续下游处理。
        verifyNoInteractions(transport);
    }

    @Test
    // 验证模型未配置时明确报不可用，并且完全不调用网络传输。
    void unconfiguredProviderFailsClearlyWithoutTransport() {
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        RuntimeException failure = assertThrows(ChatProviderUnavailableException.class,
                () -> new OpenAiCompatibleChatClient(new ChatProperties(), mapper, transport, kind -> { }).complete(request));
        // 确认被检查条件成立，验证当前流状态或传输结果。
        assertTrue(failure.getMessage().contains("not configured"));
        // 确认HTTP 传输模拟器未发生额外交互，证明此路径没有继续下游处理。
        verifyNoInteractions(transport);
    }

    // 根据参数 baseUrl 与 retries 创建测试聊天适配器，使用占位认证值和模拟 HTTP 传输。 参数：baseUrl 表示待验证的供应商基础地址；retries 表示允许的最大额外重试次数。
    private OpenAiCompatibleChatClient client(String baseUrl, int retries) {
        // 返回使用占位认证和模拟传输的聊天适配器，字段由本辅助方法参数和固定测试基准提供。
        return new OpenAiCompatibleChatClient(new ChatProperties(baseUrl, KEY, "qwen-test",
                Duration.ofSeconds(1), retries, 64, 0), mapper, transport, kind -> { });
    }

    // 同一业务断言针对多组故障或模式参数重复执行。
    @ParameterizedTest
    // 枚举本测试要覆盖的状态码、地址或布尔模式。
    @ValueSource(booleans = {false, true})
    // 验证每日模型预算对普通请求和流式请求都在网络发送前生效。 参数：streaming 表示本轮使用流式还是普通聊天请求。
    void dailyBudgetBlocksBothCompletionAndStreamBeforeTransport(boolean streaming) {
        // 模拟依赖 budget 的返回与失败，隔离外部调用。
        var budget = org.mockito.Mockito.mock(com.example.smartmall.shared.model.ModelCallBudget.class);
        // 注入依赖故障，验证此业务环节失败时不会泄漏细节或继续错误读写。
        org.mockito.Mockito.doThrow(new com.example.smartmall.shared.error.RateLimitException(3600))
                // 把上述模拟返回或回调绑定到指定依赖调用。
                .when(budget).consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.CHAT);
        // 创建兼容聊天适配器，使用模拟传输和占位认证配置，注入当前测试的模拟协作者。
        var adapter = new OpenAiCompatibleChatClient(new ChatProperties("https://provider.example/v1", KEY,
                "qwen-test", Duration.ofSeconds(1), 2, 64, 0), mapper, transport, budget);
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThrows(com.example.smartmall.shared.error.RateLimitException.class, () -> {
            // 按参数选择流式或普通调用，让同一预算断言覆盖两个入口。
            if (streaming) adapter.stream(request, delta -> { });
            // 按当前输入或状态选择本场景需要的分支，构造对应的成功或拒绝条件。
            else adapter.complete(request);
        });
        // 确认HTTP 传输模拟器未发生额外交互，证明此路径没有继续下游处理。
        verifyNoInteractions(transport);
        // 核对确实按当次限额消耗账号或游客请求额度，使用断言中给定的所有者、状态和业务参数。
        verify(budget).consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.CHAT);
    }

    // 为模拟 HTTP 传输设置参数 status 状态码与 body 响应正文。 参数：status 表示模拟 HTTP 状态码或消息生成状态；body 表示模拟模型或 HTTP 返回的原始正文。
    private void respond(int status, String body) throws Exception {
        // 准备模拟行为：发送模拟 HTTP 请求或经状态校验的 SSE 事件，不访问真实外部服务。
        doReturn(response(status, body)).when(transport).send(any(), any());
    }

    // 订阅测试请求的 BodyPublisher，并把收集到的 UTF-8 正文解析为 JSON 以校验请求。 参数：request 表示要读取正文或执行编排的请求对象。
    private JsonNode readBody(HttpRequest request) throws Exception {
        // 准备收集测试请求 BodyPublisher 字节的 UTF-8 订阅器。
        var subscriber = HttpResponse.BodySubscribers.ofString(java.nio.charset.StandardCharsets.UTF_8);
        request.bodyPublisher().orElseThrow().subscribe(new java.util.concurrent.Flow.Subscriber<>() {
            // 将订阅交给正文收集器，让收集器申请并接收测试请求字节。 参数：subscription 表示请求正文发布器的订阅。
            public void onSubscribe(java.util.concurrent.Flow.Subscription subscription) { subscriber.onSubscribe(subscription); }
            // 将本次收到的字节缓冲区转交正文收集器。 参数：item 表示本次收到的请求字节块。
            public void onNext(java.nio.ByteBuffer item) { subscriber.onNext(List.of(item)); }
            // 把请求正文发布器的失败转交给收集器。 参数：throwable 表示正文流发布失败的异常。
            public void onError(Throwable throwable) { subscriber.onError(throwable); }
            // 通知正文收集器已经收到全部请求字节。
            public void onComplete() { subscriber.onComplete(); }
        });
        // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
        return mapper.readTree(subscriber.getBody().toCompletableFuture().get());
    }

    // 仅抑制模拟泛型对象时产生的编译警告，不改变测试行为。
    @SuppressWarnings("unchecked")
    // 构造指定状态码与字符串正文的模拟 HTTP 响应。 参数：status 表示模拟 HTTP 状态码或消息生成状态；body 表示模拟模型或 HTTP 返回的原始正文。
    private HttpResponse<String> response(int status, String body) {
        // 模拟依赖 response 的返回与失败，隔离外部调用。
        HttpResponse<String> response = mock(HttpResponse.class);
        // 设置模拟依赖时返回 status。
        when(response.statusCode()).thenReturn(status);
        // 设置模拟依赖时返回 body。
        when(response.body()).thenReturn(body);
        // 准备业务返回值或模拟 HTTP 响应，供状态与响应头断言。
        return response;
    }

    // 仅抑制模拟泛型对象时产生的编译警告，不改变测试行为。
    @SuppressWarnings("unchecked")
    // 把传入 SSE 行按换行拼接成 UTF-8 输入流，模拟供应商流式 HTTP 响应。 参数：status 表示模拟 HTTP 状态码或消息生成状态；body 表示模拟模型或 HTTP 返回的原始正文。
    private HttpResponse<java.io.InputStream> streamResponse(int status, Stream<String> body) {
        // 模拟依赖 response 的返回与失败，隔离外部调用。
        HttpResponse<java.io.InputStream> response = mock(HttpResponse.class);
        // 设置模拟依赖时返回 status。
        when(response.statusCode()).thenReturn(status);
        // 设置模拟依赖时返回 显式构造的 ByteArrayInputStream 业务基准。
        when(response.body()).thenReturn(new java.io.ByteArrayInputStream(
                body.collect(java.util.stream.Collectors.joining("\n")).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        // 准备业务返回值或模拟 HTTP 响应，供状态与响应头断言。
        return response;
    }
}
