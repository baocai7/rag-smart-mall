package com.example.smartmall.embedding;

// 引入 assertEquals，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 assertFalse，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.junit.jupiter.api.Assertions.assertFalse;
// 引入 assertNull，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.junit.jupiter.api.Assertions.assertNull;
// 引入 assertThrows，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 assertTrue，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.junit.jupiter.api.Assertions.assertTrue;
// 引入 any，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.mockito.ArgumentMatchers.any;
// 引入 doReturn，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.mockito.Mockito.doReturn;
// 引入 mock，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.mockito.Mockito.mock;
// 引入 times，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.mockito.Mockito.times;
// 引入 verify，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.mockito.Mockito.verify;
// 引入 verifyNoInteractions，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 when，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.mockito.Mockito.when;

// 引入 EmbeddingDimensionMismatchException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
// 引入 EmbeddingQuotaExhaustedException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入 EmbeddingProperties，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
// 引入 OpenAiCompatibleEmbeddingClient，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.infrastructure.OpenAiCompatibleEmbeddingClient;
// 引入 JsonNode，提供JSON 编解码与结构化数据处理。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper，提供JSON 编解码与结构化数据处理。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 IOException，提供时间、集合、数值或传输等基础类型。
import java.io.IOException;
// 引入 HttpClient，提供时间、集合、数值或传输等基础类型。
import java.net.http.HttpClient;
// 引入 HttpRequest，提供时间、集合、数值或传输等基础类型。
import java.net.http.HttpRequest;
// 引入 HttpResponse，提供时间、集合、数值或传输等基础类型。
import java.net.http.HttpResponse;
// 引入 HttpTimeoutException，提供时间、集合、数值或传输等基础类型。
import java.net.http.HttpTimeoutException;
// 引入 ByteBuffer，提供时间、集合、数值或传输等基础类型。
import java.nio.ByteBuffer;
// 引入 StandardCharsets，提供时间、集合、数值或传输等基础类型。
import java.nio.charset.StandardCharsets;
// 引入 Duration，提供时间、集合、数值或传输等基础类型。
import java.time.Duration;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Flow，提供时间、集合、数值或传输等基础类型。
import java.util.concurrent.Flow;
// 引入 Test，提供断言或替身工具，用于隔离依赖并验证行为。
import org.junit.jupiter.api.Test;
// 引入 ParameterizedTest，提供断言或替身工具，用于隔离依赖并验证行为。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 ValueSource，提供断言或替身工具，用于隔离依赖并验证行为。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 ArgumentCaptor，提供断言或替身工具，用于隔离依赖并验证行为。
import org.mockito.ArgumentCaptor;

// 通过 HTTP 和预算替身验证向量适配器请求、索引顺序、协议校验、重试、中断与脱敏行为。
class OpenAiCompatibleEmbeddingClientTests {

    // 合法的单条二维向量 JSON 样例，供成功恢复路径复用。
    private static final String VALID = "{\"data\":[{\"index\":0,\"embedding\":[0.1,0.2]}]}";
    // 纯测试占位认证文本，不是实际服务密钥。
    private static final String TEST_CREDENTIAL = "adapter-test-placeholder";
    // 使用真实 JSON 编解码器，检验请求和响应结构。
    private final ObjectMapper mapper = new ObjectMapper();
    // 以 Mockito 传输替身截获请求并控制状态码，不连接外部供应商。
    private final HttpClient transport = mock(HttpClient.class);
    // 用预算替身验证每次真实请求尝试是否计数。
    private final com.example.smartmall.shared.model.ModelCallBudget budget =
            mock(com.example.smartmall.shared.model.ModelCallBudget.class);

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 验证 v4 模型会把旧的 32 条批量配置收紧为十条，超量输入在发送前失败。
    void dashScopeV4CapsLegacyBatchSettingBeforeSendingRequest() {
        // 构造旧批量值 32 的 v4 测试配置，观察模型上限是否生效。
        var properties = new EmbeddingProperties("https://provider.example/v1", TEST_CREDENTIAL,
                "text-embedding-v4", 2, Duration.ofSeconds(1), 32, 0);
        // 注入 JSON、传输和预算替身，隔离真实网络。
        var client = new OpenAiCompatibleEmbeddingClient(properties, mapper, transport, budget);
        // 实际可用批量必须是 v4 的十条上限。
        assertEquals(10, client.maxBatchSize());
        // 断言输入超量在领域校验中失败，不进入供应商请求。
        assertThrows(IllegalArgumentException.class,
                // 构造十一条文本，超过模型限制以触发输入拒绝。
                () -> client.embed(java.util.Collections.nCopies(11, "test")));
        // 断言非法输入或非法端点在任何 HTTP 调用之前被阻止。
        verifyNoInteractions(transport);
    }

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 验证首请求暂时失败后，第二次预算检查可阻止重试发送，且两次尝试都计入预算检查。
    void dailyBudgetCountsRetriesAndBlocksTransportBeforeNextAttempt() throws Exception {
        // 模拟供应商暂时不可用，驱动适配器进入重试链路。
        respond(503, "{}");
        // 第一次预算放行，第二次抛限流异常，模拟当日调用额度用尽。
        org.mockito.Mockito.doNothing().doThrow(new com.example.smartmall.shared.error.RateLimitException(3600))
                .when(budget).consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING);
        // 预算异常应向上传播，不能被供应商重试机制吞掉。
        assertThrows(com.example.smartmall.shared.error.RateLimitException.class,
                // 允许两次额外重试，但实际会在第二次发送前被预算阻止。
                () -> client("https://provider.example/v1", 2).embed(List.of("synthetic")));
        // 断言只发送一次，证明协议、额度或中断错误没有触发无效重试。
        verify(transport, times(1)).send(any(), any());
        // 首次调用与下一次重试都必须执行预算消耗检查。
        verify(budget, times(2)).consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING);
    }

    // 对下方参数集逐项运行同一业务契约断言，覆盖各类边界输入。
    @ParameterizedTest
    // 提供本场景覆盖的输入变体，逐项验证地址、状态码或响应格式边界。
    @ValueSource(strings = {"https://provider.example", "https://provider.example/v1/",
            "https://provider.example/compatible-mode/v1", "http://127.0.0.1:8080/v1",
            "http://localhost:8080", "http://[::1]:8080/v1"})
    // 参数化验证基础路径补齐、请求认证及维数；乱序返回的向量仍与原文本位置一致。
    void sendsExplicitDimensionsAndPreservesTextVectorAssociation(String baseUrl) throws Exception {
        // 供应商故意先返回输入索引一再返回零，验证适配器可恢复文本与向量的正确顺序。
        respond(200, "{\"data\":[{\"index\":1,\"embedding\":[0.3,0.4]},"
                + "{\"index\":0,\"embedding\":[0.1,0.2]}]}");
        // 对两条不同商品文本执行向量化，观察结果是否恢复输入顺序。
        var result = client(baseUrl, 0).embed(List.of("商品甲", "商品乙"));
        // 返回位置零必须保存原输入零对应的坐标，而不是供应商数组中的第一项。
        assertEquals(List.of(0.1, 0.2), result.get(0).values());
        // 返回第二项的批内索引仍为一。
        assertEquals(1, result.get(1).index());
        // 捕获真正送入 HTTP 传输替身的请求，检查线上协议。
        ArgumentCaptor<HttpRequest> capture = ArgumentCaptor.forClass(HttpRequest.class);
        // 断言实际调用发送，并取出请求对象供后续验证。
        verify(transport).send(capture.capture(), any());
        // 读取捕获请求，检查端点、方法、请求头与超时。
        HttpRequest request = capture.getValue();
        // 任意受支持基础地址最终都应指向 /v1/embeddings。
        assertTrue(request.uri().getPath().endsWith("/v1/embeddings"));
        // 向量接口必须通过 POST 发送 JSON 输入。
        assertEquals("POST", request.method());
        // 验证认证值放入 Authorization 头，保持 Bearer 协议。
        assertEquals("Bearer " + TEST_CREDENTIAL, request.headers().firstValue("Authorization").orElseThrow());
        // 请求必须设置一秒测试超时，不能无期限等待。
        assertEquals(Duration.ofSeconds(1), request.timeout().orElseThrow());
        // 通过 UTF-8 字符串订阅器读取请求发布器的正文内容。
        var subscriber = HttpResponse.BodySubscribers.ofString(StandardCharsets.UTF_8);
        // 订阅请求体以还原将发送的字节，整个过程不需要网络。
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
            // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
            @Override
            // 将请求体发布器的订阅交给字符串订阅器，建立背压需求。
            public void onSubscribe(Flow.Subscription subscription) {
                // 委托字符串订阅器请求并接收正文数据。
                subscriber.onSubscribe(subscription);
            }

            // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
            @Override
            // 请求发布器逐块输出 ByteBuffer，此处适配到订阅器接受的缓冲区列表。
            public void onNext(ByteBuffer buffer) {
                // 将当前字节块包装成单元素列表交给字符串解码器。
                subscriber.onNext(List.of(buffer));
            }

            // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
            @Override
            // 读取请求体发生错误时转交失败信号，防止测试静默忽略正文异常。
            public void onError(Throwable failure) {
                // 让下游解码任务以相同失败完成。
                subscriber.onError(failure);
            }

            // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
            @Override
            // 请求体输出结束后关闭下游订阅器。
            public void onComplete() {
                // 触发字符串聚合完成，使后面的 Future 能获得完整正文。
                subscriber.onComplete();
            }
        });
        // 等待请求体聚合完毕并解析 JSON，以真实序列化结果作为断言对象。
        JsonNode payload = mapper.readTree(subscriber.getBody().toCompletableFuture().get());
        // 检查请求明确携带两维参数，不能依赖供应商默认维数。
        assertEquals(2, payload.path("dimensions").intValue());
        // 检查使用配置中的模型名称。
        assertEquals("text-embedding-v4", payload.path("model").textValue());
        // 检查 input 数组保留两条原始文本和它们的顺序。
        assertEquals(mapper.valueToTree(List.of("商品甲", "商品乙")), payload.path("input"));
    }

    // 对下方参数集逐项运行同一业务契约断言，覆盖各类边界输入。
    @ParameterizedTest
    // 提供本场景覆盖的输入变体，逐项验证地址、状态码或响应格式边界。
    @ValueSource(strings = {
            "{\"data\":[{\"index\":0,\"embedding\":[1,2]},{\"index\":0,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"index\":0,\"embedding\":[1,2]},{\"index\":2,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"index\":-1,\"embedding\":[1,2]},{\"index\":1,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"index\":\"0\",\"embedding\":[1,2]},{\"index\":1,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"index\":0.5,\"embedding\":[1,2]},{\"index\":1,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"index\":2147483648,\"embedding\":[1,2]},{\"index\":1,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"embedding\":[1,2]},{\"index\":1,\"embedding\":[3,4]}]}"})
    // 参数化验证重复、越界、负值、缺失、字符串、小数及溢出索引都作为协议错误且不重试。
    void rejectsInvalidBatchIndicesWithoutRetry(String body) throws Exception {
        // 返回 HTTP 200 但注入当前参数提供的异常 JSON，确保成功状态也要校验正文。
        respond(200, body);
        // 断言适配器拒绝无效响应、请求或中断，避免把失败当成功向量。
        assertThrows(IllegalStateException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲", "乙")));
        // 断言只发送一次，证明协议、额度或中断错误没有触发无效重试。
        verify(transport, times(1)).send(any(), any());
    }

    // 对下方参数集逐项运行同一业务契约断言，覆盖各类边界输入。
    @ParameterizedTest
    // 提供本场景覆盖的输入变体，逐项验证地址、状态码或响应格式边界。
    @ValueSource(strings = {"", "null", "{}", "{\"data\":{}}", "{\"data\":[]}",
            "{\"data\":[null]}", "invalid provider body with sensitive text",
            "{\"data\":[{\"index\":0,\"embedding\":[\"1\",2]}]}",
            "{\"data\":[{\"index\":0,\"embedding\":[1e400,2]}]}",
            "{\"data\":[{\"index\":0,\"embedding\":{}}]}"})
    // 验证无效 JSON、数据结构或坐标都会立即失败，且不暴露原始响应。
    void rejectsProtocolFailuresWithoutRetryOrRawBodyLeak(String body) throws Exception {
        // 返回 HTTP 200 但注入当前参数提供的异常 JSON，确保成功状态也要校验正文。
        respond(200, body);
        // 捕获适配器对协议、地址或请求拒绝的安全异常，继续检查脱敏属性。
        var failure = assertThrows(IllegalStateException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        // 对外异常不保留供应商或传输原始原因，避免敏感内容沿 cause 泄露。
        assertNull(failure.getCause());
        // 异常文本中不能出现供应商错误里的敏感样例内容。
        assertFalse(failure.toString().contains("sensitive text"));
        // 断言只发送一次，证明协议、额度或中断错误没有触发无效重试。
        verify(transport, times(1)).send(any(), any());
    }

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 返回一维向量但配置要求二维时，立即抛维度异常且只发送一次。
    void dimensionMismatchIsNotRetried() throws Exception {
        // 模拟 HTTP 成功但向量仅一维；配置要求二维，所以应触发维数不匹配。
        respond(200, "{\"data\":[{\"index\":0,\"embedding\":[1]}]}");
        // 维数不符应具有明确异常类型，不视为暂时网络故障。
        assertThrows(EmbeddingDimensionMismatchException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        // 断言只发送一次，证明协议、额度或中断错误没有触发无效重试。
        verify(transport, times(1)).send(any(), any());
    }

    // 对下方参数集逐项运行同一业务契约断言，覆盖各类边界输入。
    @ParameterizedTest
    // 提供本场景覆盖的输入变体，逐项验证地址、状态码或响应格式边界。
    @ValueSource(ints = {400, 401, 403, 422, 302})
    // 参数化验证 4xx 请求拒绝及重定向不重试，并隐藏原始错误正文。
    void doesNotRetryRejectedRequests(int status) throws Exception {
        // 给不同拒绝状态附上敏感正文样例，检验错误归类与脱敏。
        respond(status, "sensitive provider error");
        // 捕获适配器对协议、地址或请求拒绝的安全异常，继续检查脱敏属性。
        var failure = assertThrows(IllegalStateException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        // 异常文本中不能出现供应商错误里的敏感样例内容。
        assertFalse(failure.toString().contains("sensitive"));
        // 断言只发送一次，证明协议、额度或中断错误没有触发无效重试。
        verify(transport, times(1)).send(any(), any());
    }

    // 对下方参数集逐项运行同一业务契约断言，覆盖各类边界输入。
    @ParameterizedTest
    // 提供本场景覆盖的输入变体，逐项验证地址、状态码或响应格式边界。
    @ValueSource(ints = {429, 500, 503})
    // 限流或服务器错误允许重试，下一次成功后应返回正常向量。
    void retriesTransientStatusThenRecovers(int status) throws Exception {
        // 为连续两次发送依次安排暂时失败和合法成功响应。
        doReturn(response(status, "unavailable"), response(200, VALID))
                .when(transport).send(any(), any());
        // 断言失败后恢复的请求最终得到一条向量。
        assertEquals(1, client("https://provider.example/v1", 2).embed(List.of("甲")).size());
        // 断言暂时失败后仅追加一次成功尝试。
        verify(transport, times(2)).send(any(), any());
    }

    // 对下方参数集逐项运行同一业务契约断言，覆盖各类边界输入。
    @ParameterizedTest
    // 提供本场景覆盖的输入变体，逐项验证地址、状态码或响应格式边界。
    @ValueSource(ints = {400, 429})
    // 参数化验证 400 或 429 中的额度耗尽优先于普通限流，且永不重试或泄露响应。
    void quotaExhaustionIsTypedAndNeverRetriedOrLeaked(int status) throws Exception {
        // 构造嵌套 error.code 的免费额度耗尽响应，并附带必须被脱敏的原始说明。
        respond(status, "{\"error\":{\"code\":\"AllocationQuota.FreeTierOnly\","
                + "\"message\":\"sensitive provider content\"}}");
        // 捕获专用额度不足异常，供后续检查稳定错误码和脱敏。
        var failure = assertThrows(EmbeddingQuotaExhaustedException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        // 额度失败对外暴露统一业务码，无需调用方解析供应商编码。
        assertEquals("MODEL_QUOTA_EXHAUSTED", failure.errorCode());
        // 对外异常不保留供应商或传输原始原因，避免敏感内容沿 cause 泄露。
        assertNull(failure.getCause());
        // 异常文本中不能出现供应商错误里的敏感样例内容。
        assertFalse(failure.toString().contains("sensitive"));
        // 断言只发送一次，证明协议、额度或中断错误没有触发无效重试。
        verify(transport, times(1)).send(any(), any());
    }

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 验证顶层 insufficient_quota 结构同样会被识别，不要求嵌套 error 对象。
    void recognizesTopLevelQuotaCodeWithoutRetainingProviderBody() throws Exception {
        // 构造顶层额度不足响应，并包含不应泄露的原始消息。
        respond(400, "{\"code\":\"insufficient_quota\",\"message\":\"sensitive\"}");
        // 预期识别为不可重试的额度不足异常。
        assertThrows(EmbeddingQuotaExhaustedException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        // 断言只发送一次，证明协议、额度或中断错误没有触发无效重试。
        verify(transport, times(1)).send(any(), any());
    }

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 持续 I/O 失败时最多首次加两次重试，最后异常不含原始传输 cause。
    void transportRetriesAreBoundedAndDoNotLeakCause() throws Exception {
        // 模拟每次网络发送都失败，异常中刻意放入敏感诊断样例。
        when(transport.send(any(), any())).thenThrow(new IOException("sensitive transport details"));
        // 捕获耗尽重试后的异常，验证最终错误已脱敏。
        var failure = assertThrows(RuntimeException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        // 对外异常不保留供应商或传输原始原因，避免敏感内容沿 cause 泄露。
        assertNull(failure.getCause());
        // 异常文本中不能出现供应商错误里的敏感样例内容。
        assertFalse(failure.toString().contains("sensitive"));
        // 两次额外重试加首次请求合计三次，证明重试有明确上限。
        verify(transport, times(3)).send(any(), any());
    }

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 超时属于可重试传输故障，下一次响应成功时可以恢复。
    void retriesTimeoutThenRecovers() throws Exception {
        // 第一次发送抛超时，链式安排下一次返回有效向量。
        when(transport.send(any(), any())).thenThrow(new HttpTimeoutException("timeout"))
                .thenAnswer(invocation -> response(200, VALID));
        // 断言失败后恢复的请求最终得到一条向量。
        assertEquals(1, client("https://provider.example/v1", 1).embed(List.of("甲")).size());
        // 断言暂时失败后仅追加一次成功尝试。
        verify(transport, times(2)).send(any(), any());
    }

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 中断立即终止请求且恢复线程标志，不能继续消耗重试额度。
    void interruptionStopsRetryAndPreservesInterruptFlag() throws Exception {
        // 模拟同步 HTTP 调用被中断。
        when(transport.send(any(), any())).thenThrow(new InterruptedException());
        try {
            // 断言适配器拒绝无效响应、请求或中断，避免把失败当成功向量。
            assertThrows(IllegalStateException.class,
                    () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
            // 验证适配器捕获中断后重新设置了当前线程中断状态。
            assertTrue(Thread.currentThread().isInterrupted());
            // 断言只发送一次，证明协议、额度或中断错误没有触发无效重试。
            verify(transport, times(1)).send(any(), any());
        // 无论断言成败都恢复测试线程环境，避免污染其他测试。
        } finally {
            // 清除本用例主动制造的中断标志，此处没有文件或数据清理。
            Thread.interrupted();
        }
    }

    // 对下方参数集逐项运行同一业务契约断言，覆盖各类边界输入。
    @ParameterizedTest
    // 提供本场景覆盖的输入变体，逐项验证地址、状态码或响应格式边界。
    @ValueSource(strings = {"http://provider.example/v1", "ftp://provider.example/v1",
            "https://user:password@provider.example/v1", "https://provider.example/v1?key=secret",
            "https://provider.example/v1#fragment", "not a URL", "/relative/path"})
    // 参数化验证非安全协议、非回环 HTTP、URL 凭证、查询或片段等在发送认证前就被拒绝。
    void rejectsUnsafeBaseUrlsBeforeSendingCredentials(String baseUrl) {
        // 捕获适配器对协议、地址或请求拒绝的安全异常，继续检查脱敏属性。
        var failure = assertThrows(IllegalStateException.class,
                () -> client(baseUrl, 2).embed(List.of("甲")));
        // 对外异常不保留供应商或传输原始原因，避免敏感内容沿 cause 泄露。
        assertNull(failure.getCause());
        // 抛出的异常不能复述可能含凭证或敏感参数的输入 URL。
        assertFalse(failure.toString().contains(baseUrl));
        // 断言非法输入或非法端点在任何 HTTP 调用之前被阻止。
        verifyNoInteractions(transport);
    }

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 验证 null、空列表、空白文本及超批量输入都不会发起 HTTP 请求。
    void rejectsInvalidBatchBeforeSending() {
        // 创建最多两条输入的客户端，用于覆盖各非法批量分支。
        var adapter = client("https://provider.example/v1", 2);
        // null 批量必须在输入校验阶段失败。
        assertThrows(IllegalArgumentException.class, () -> adapter.embed(null));
        // 空批量不可调用模型。
        assertThrows(IllegalArgumentException.class, () -> adapter.embed(List.of()));
        // 仅空白的文本不可消耗向量额度。
        assertThrows(IllegalArgumentException.class, () -> adapter.embed(List.of(" ")));
        // 三条输入超过此测试配置的两条上限，必须提前拒绝。
        assertThrows(IllegalArgumentException.class, () -> adapter.embed(List.of("甲", "乙", "丙")));
        // 断言非法输入或非法端点在任何 HTTP 调用之前被阻止。
        verifyNoInteractions(transport);
    }

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 验证配置 toString 不暴露认证文本和地址查询参数，但保留脱敏标记。
    void configurationRenderingRedactsKeyAndUrl() {
        // 构造带敏感样例查询参数的配置并生成日志文本，不发送网络请求。
        String rendering = properties("https://provider.example/v1?secret=hidden", 0).toString();
        // 日志表示不能包含测试认证值，生产密钥遵循同一逻辑。
        assertFalse(rendering.contains(TEST_CREDENTIAL));
        // 日志表示也不能携带基础地址中的敏感查询值。
        assertFalse(rendering.contains("hidden"));
        // 明确展示密钥已隐藏，而不是打印实际认证内容。
        assertTrue(rendering.contains("<redacted>"));
    }

    // 使用指定地址和重试次数创建受控客户端，复用传输与预算替身。
    private OpenAiCompatibleEmbeddingClient client(String baseUrl, int retries) {
        // 完整注入依赖，避免测试意外创建真实网络客户端。
        return new OpenAiCompatibleEmbeddingClient(properties(baseUrl, retries), mapper, transport, budget);
    }

    // 创建二维、每批两条和一秒超时的测试配置，重试参数由用例决定。
    private EmbeddingProperties properties(String baseUrl, int retries) {
        // 所有用例使用同一占位密钥和 v4 模型，保证只改变待验证条件。
        return new EmbeddingProperties(baseUrl, TEST_CREDENTIAL, "text-embedding-v4", 2,
                Duration.ofSeconds(1), 2, retries);
    }

    // 设置下一次及后续发送返回相同的状态和正文样例。
    private void respond(int status, String body) throws Exception {
        // 将构造的响应替身绑定到任意 HTTP 发送参数。
        doReturn(response(status, body)).when(transport).send(any(), any());
    }

    // 抑制已知泛型转换警告；具体转换仍由代码契约约束。
    @SuppressWarnings("unchecked")
    // 创建只提供状态码和正文的最小 HTTP 响应替身。
    private HttpResponse<String> response(int status, String body) {
        // Mockito 模拟响应对象，不依赖实际服务器。
        HttpResponse<String> response = mock(HttpResponse.class);
        // 指定适配器会读取到的 HTTP 状态码。
        when(response.statusCode()).thenReturn(status);
        // 指定适配器解析的 JSON 或故障正文。
        when(response.body()).thenReturn(body);
        // 返回响应替身供顺序响应或固定响应设置复用。
        return response;
    }
}
