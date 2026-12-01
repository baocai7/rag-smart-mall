package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;

// 引入 EmbeddingQuotaExhaustedException 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入 EmbeddingUnavailableException 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.embedding.domain.EmbeddingUnavailableException;
// 引入向量客户端的领域或应用类型，供本集成场景使用。
import com.example.smartmall.embedding.infrastructure.*;
// 引入RAG 与导购的领域或应用类型，供本集成场景使用。
import com.example.smartmall.rag.application.*;
// 引入RAG 与导购的领域或应用类型，供本集成场景使用。
import com.example.smartmall.rag.domain.*;
// 引入RAG 与导购的领域或应用类型，供本集成场景使用。
import com.example.smartmall.rag.infrastructure.*;
// 引入模型调用预算，供本集成场景调用或断言。
import com.example.smartmall.shared.model.ModelCallBudget;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 读取合成服务商请求并写回测试响应。
import com.sun.net.httpserver.HttpExchange;
// 启动本地合成服务商，控制 HTTP 响应和故障时机。
import com.sun.net.httpserver.HttpServer;
// 使用流与字节 IO 处理上传内容或模拟 HTTP 响应。
import java.io.*;
// 使用网络地址类型建立本地应用或模拟服务连接。
import java.net.*;
// 通过真实 HTTP 连接调用被测应用或模拟服务商。
import java.net.http.HttpClient;
// 明确以 UTF-8 编解码 JSON、SSE 或上传内容。
import java.nio.charset.StandardCharsets;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.*;
// 跨线程统计模型调用、预算或故障发生次数。
import java.util.concurrent.atomic.AtomicInteger;
// 使用 JUnit 测试与生命周期注解，编排场景和资源释放。
import org.junit.jupiter.api.*;

/** Real loopback HTTP traffic with synthetic payloads and placeholder credentials only. */
// 验证真实回环 HTTP 下的向量与聊天客户端协议：维度与顺序、SSE 分段 UTF-8、额度与有界重试、取消以及执行超时。
class ModelProviderHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义请求场景常量，为后续业务输入与断言提供稳定基准。
    static final ChatClient.ChatRequest REQUEST = new ChatClient.ChatRequest(
            List.of(new ChatClient.Message("user", "synthetic question")), 64, 0);
    // 定义合成 SSE 增量帧场景常量，为后续业务输入与断言提供稳定基准。
    static final String DELTA = "data: {\"choices\":[{\"delta\":{\"content\":\"你好\"}}]}\n\n";
    // 保存本地模拟 HTTP 服务，供后续步骤读取、传递或核对本次业务结果。
    HttpServer server;
    // 保存模拟服务线程池，供后续步骤读取、传递或核对本次业务结果。
    ExecutorService serverThreads;
    // 保存模拟服务基础地址，供后续步骤读取、传递或核对本次业务结果。
    String baseUrl;
    // 保存服务商调用计数，供后续步骤读取、传递或核对本次业务结果。
    AtomicInteger calls;
    // 保存预算预占计数，供后续步骤读取、传递或核对本次业务结果。
    AtomicInteger reservations;
    // 保存模型调用预算接口，供后续步骤读取、传递或核对本次业务结果。
    ModelCallBudget budget;

    // 每个测试前准备夹具和认证状态，隔离不同场景。
    @BeforeEach
    // 启动本地合成服务商并初始化请求与预算计数，供真实 HTTP 客户端测试使用。
    void start() throws Exception {
        // 在本地回环地址的随机端口创建合成服务商，避免占用固定端口。
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        serverThreads = Executors.newCachedThreadPool();
        // 为模拟 HTTP 服务指定执行线程池，以支持并发与阻塞故障场景。
        server.setExecutor(serverThreads);
        // 启动本地模拟服务，真实客户端随后通过回环 HTTP 访问它。
        server.start();
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
        calls = new AtomicInteger();
        // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
        reservations = new AtomicInteger();
        // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
        budget = kind -> reservations.incrementAndGet();
    }

    // 每个测试结束后执行恢复、归档或资源释放。
    @AfterEach
    // 释放本测试创建的连接、线程或本地服务，避免占用后续场景资源。
    void close() {
        // 关闭测试创建的连接、线程或本地服务，释放本场景资源。
        if (server != null) server.stop(0);
        // 关闭测试创建的连接、线程或本地服务，释放本场景资源。
        if (serverThreads != null) serverThreads.shutdownNow();
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证向量请求显式携带维度，并将服务商乱序返回的向量恢复为输入顺序。
    void embeddingsSendExplicitDimensionsAndRestoreOutOfOrderVectors() throws Exception {
        // 注册本地合成服务商路由，按该场景返回错误、向量或 SSE，用真实 HTTP 验证重试与解析。
        context("/v1/embeddings", exchange -> {
            // 核对 HTTP 响应头，验证会话绑定、幂等回放或内容类型等协议约定。
            assertThat(exchange.getRequestHeaders().getFirst("Authorization")).isEqualTo("Bearer synthetic-placeholder");
            // 读取模拟服务实际收到的请求体，校验客户端载荷或记录提示词。
            var payload = JSON.readTree(exchange.getRequestBody().readAllBytes());
            // 核对 JSON 中的维度，确认实际业务数据符合本场景的期望值。
            assertThat(payload.path("dimensions").intValue()).isEqualTo(2);
            // 核对 JSON 中的模型输入数据，确认实际业务数据符合本场景的期望值。
            assertThat(payload.path("input").size()).isEqualTo(2);
            // 按指定状态码、内容类型和字节内容返回模拟服务商响应。
            reply(exchange, 200, "application/json", "{\"data\":[{\"index\":1,\"embedding\":[3,4]},"
                    + "{\"index\":0,\"embedding\":[1,2]}]}");
        });
        // 调用真实向量客户端，保存结果用于核对服务商乱序响应是否被恢复到输入顺序。
        var vectors = embeddings(2).embed(List.of("synthetic one", "synthetic two"));
        // 核对返回的向量结果的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(vectors).extracting(vector -> vector.index()).containsExactly(0, 1);
        // 核对返回的向量结果的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(vectors.getFirst().values()).containsExactly(1d, 2d);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(calls.get()).isEqualTo(1);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(reservations.get()).isEqualTo(1);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证向量额度耗尽立即终止，不重试且不把服务商私有错误内容暴露给调用方。
    void embeddingQuotaNeverRetriesAndProviderBodyNeverEscapes() {
        // 注册本地合成服务商路由，按该场景返回错误、向量或 SSE，用真实 HTTP 验证重试与解析。
        context("/v1/embeddings", exchange -> reply(exchange, 400, "application/json",
                "{\"error\":{\"code\":\"AllocationQuota.FreeTierOnly\",\"message\":\"private-body\"}}"));
        // 断言该操作被拒绝或失败并抛出 EmbeddingQuotaExhaustedException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> embeddings(2).embed(List.of("synthetic")))
                .isInstanceOf(EmbeddingQuotaExhaustedException.class).hasMessageNotContaining("private-body");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(calls.get()).isEqualTo(1);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证向量服务短暂故障会有界重试，每次实际请求分别预占预算。
    void embeddingTransientRetriesConsumeSeparateReservations() {
        // 注册本地合成服务商路由，按该场景返回错误、向量或 SSE，用真实 HTTP 验证重试与解析。
        context("/v1/embeddings", exchange -> reply(exchange, calls.get() < 3 ? 503 : 200,
                "application/json", calls.get() < 3 ? "{}" : "{\"data\":[{\"index\":0,\"embedding\":[1,2]}]}"));
        // 核对向量客户端的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(embeddings(2).embed(List.of("synthetic"))).hasSize(1);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(calls.get()).isEqualTo(3);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(reservations.get()).isEqualTo(3);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证重试耗尽后抛出安全的向量服务不可用异常，去除私有响应与底层异常链。
    void exhaustedTransientEmbeddingRetriesExposeTypedSafeFailure() {
        // 注册本地合成服务商路由，按该场景返回错误、向量或 SSE，用真实 HTTP 验证重试与解析。
        context("/v1/embeddings", exchange -> reply(exchange, 503, "application/json", "private-body"));
        // 断言该操作被拒绝或失败并抛出 EmbeddingUnavailableException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> embeddings(2).embed(List.of("synthetic")))
                .isInstanceOf(EmbeddingUnavailableException.class)
                .hasMessage("Embedding provider is temporarily unavailable.")
                .hasNoCause();
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(calls.get()).isEqualTo(3);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(reservations.get()).isEqualTo(3);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 按字节切开中文 UTF-8 与 SSE 帧，验证增量、用量帧和结束标志解析完整。
    void streamingParsesSplitUtf8BytesAndUsageOnlyFrame() {
        // 注册本地合成服务商路由，按该场景返回错误、向量或 SSE，用真实 HTTP 验证重试与解析。
        context("/v1/chat/completions", exchange -> {
            // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            // 发送模拟响应状态与长度；流式响应允许后续分段写出字节。
            exchange.sendResponseHeaders(200, 0);
            // 保存响应字节，供后续步骤读取、传递或核对本次业务结果。
            byte[] bytes = (": keepalive\n\n" + DELTA
                    + "data: {\"choices\":[],\"usage\":{\"total_tokens\":5}}\n\n"
                    + "data: [DONE]\n\n").getBytes(StandardCharsets.UTF_8);
            // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
            try (var out = exchange.getResponseBody()) {
                // 向真实 HTTP 响应流写出合成字节，验证客户端实际读取行为。
                for (byte value : bytes) { out.write(value); out.flush(); }
            }
        });
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        List<ChatClient.ChatDelta> deltas = new ArrayList<>();
        // 调用场景业务接口并保存结果供后续验证。
        chat(2).stream(REQUEST, deltas::add);
        // 核对实际收到的流式增量的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(deltas).extracting(ChatClient.ChatDelta::text).containsExactly("你好", "", "");
        // 核对实际收到的流式增量与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(deltas.get(1).usage().totalTokens()).isEqualTo(5);
        // 核对实际收到的流式增量的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(deltas.getLast().done()).isTrue();
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(calls.get()).isEqualTo(1);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证聊天接口额度不足时流式和非流式请求均不重试。
    void quotaHttp429IsNotRetriedForStreamingOrCompletion() {
        // 注册本地合成服务商路由，按该场景返回错误、向量或 SSE，用真实 HTTP 验证重试与解析。
        context("/v1/chat/completions", exchange -> reply(exchange, 429, "application/json",
                "{\"error\":{\"code\":\"insufficient_quota\",\"message\":\"private-body\"}}"));
        // 断言该操作被拒绝或失败，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> chat(2).stream(REQUEST, delta -> { }))
                .isInstanceOf(ChatProviderQuotaExhaustedException.class).hasMessageNotContaining("private-body");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(calls.get()).isEqualTo(1);
        // 断言该操作被拒绝或失败并抛出 ChatProviderQuotaExhaustedException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> chat(2).complete(REQUEST)).isInstanceOf(ChatProviderQuotaExhaustedException.class);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(calls.get()).isEqualTo(2);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(reservations.get()).isEqualTo(2);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证尚未输出 token 的流式 503 可重试，并计入每次实际请求预算。
    void streamCanRetryHttp503BeforeAnyTokens() {
        // 注册本地合成服务商路由，按该场景返回错误、向量或 SSE，用真实 HTTP 验证重试与解析。
        context("/v1/chat/completions", exchange -> reply(exchange, calls.get() == 1 ? 503 : 200,
                // 调用场景业务接口并保存结果供后续验证。
                calls.get() == 1 ? "application/json" : "text/event-stream",
                // 调用场景业务接口并保存结果供后续验证。
                calls.get() == 1 ? "{}" : DELTA + "data: [DONE]\n\n"));
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        List<ChatClient.ChatDelta> deltas = new ArrayList<>();
        // 调用场景业务接口并保存结果供后续验证。
        chat(2).stream(REQUEST, deltas::add);
        // 核对实际收到的流式增量的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(deltas).extracting(ChatClient.ChatDelta::text).containsExactly("你好", "");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(calls.get()).isEqualTo(2);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(reservations.get()).isEqualTo(2);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证部分 token 已输出后异常 EOF 直接失败，防止重启生成造成重复内容。
    void eofAfterPartialTokenFailsWithoutRestartingGeneration() {
        // 注册本地合成服务商路由，按该场景返回错误、向量或 SSE，用真实 HTTP 验证重试与解析。
        context("/v1/chat/completions", exchange -> reply(exchange, 200, "text/event-stream", DELTA));
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        List<ChatClient.ChatDelta> deltas = new ArrayList<>();
        // 断言该操作被拒绝或失败并抛出 ChatProviderUnavailableException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> chat(2).stream(REQUEST, deltas::add))
                .isInstanceOf(ChatProviderUnavailableException.class);
        // 核对实际收到的流式增量的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(deltas).hasSize(1);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(calls.get()).isEqualTo(1);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证消费端取消信号向上传播，服务商请求不会因此重新生成。
    void sinkCancellationPropagatesAndDoesNotRestartProvider() {
        // 注册本地合成服务商路由，按该场景返回错误、向量或 SSE，用真实 HTTP 验证重试与解析。
        context("/v1/chat/completions", exchange -> reply(exchange, 200, "text/event-stream",
                DELTA + DELTA + "data: [DONE]\n\n"));
        // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
        assertThatThrownBy(() -> chat(2).stream(REQUEST, delta -> { throw new CancellationException("test cancel"); }))
                .isInstanceOf(CancellationException.class);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(calls.get()).isEqualTo(1);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证超大 SSE 帧在对外发出内容之前被拒绝。
    void oversizedProviderFrameIsRejectedBeforeEmission() {
        // 注册本地合成服务商路由，按该场景返回错误、向量或 SSE，用真实 HTTP 验证重试与解析。
        context("/v1/chat/completions", exchange -> reply(exchange, 200, "text/event-stream",
                "data: " + "x".repeat(70_000) + "\n\n"));
        // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
        AtomicInteger emitted = new AtomicInteger();
        // 断言该操作被拒绝或失败并抛出 ChatProviderUnavailableException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> chat(2).stream(REQUEST, delta -> emitted.incrementAndGet()))
                .isInstanceOf(ChatProviderUnavailableException.class);
        // 断言emitted为零，确认失败或拒绝路径没有额外副作用。
        assertThat(emitted.get()).isZero();
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(calls.get()).isEqualTo(1);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证执行超时中断停滞的响应读取，并释放线程供后续任务复用。
    void executorDeadlineInterruptsStalledHttpBodyAndReleasesWorker() throws Exception {
        // 建立同步信号，控制并发请求在目标业务边界进入和释放。
        var headersSent = new CountDownLatch(1);
        // 建立同步信号，控制并发请求在目标业务边界进入和释放。
        var releaseServer = new CountDownLatch(1);
        // 注册本地合成服务商路由，按该场景返回错误、向量或 SSE，用真实 HTTP 验证重试与解析。
        context("/v1/chat/completions", exchange -> {
            // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            // 发送模拟响应状态与长度；流式响应允许后续分段写出字节。
            exchange.sendResponseHeaders(200, 0);
            // 向真实 HTTP 响应流写出合成字节，验证客户端实际读取行为。
            exchange.getResponseBody().write(": waiting\n\n".getBytes(StandardCharsets.UTF_8));
            // 立即刷新已写出的响应字节，确保分段传输或停滞场景真正发生。
            exchange.getResponseBody().flush();
            // 释放同步信号，让等待中的请求或断言继续，固定并发场景的执行顺序。
            headersSent.countDown();
            // 有界等待对端到达目标阶段或故障解除，避免并发场景无限阻塞。
            try { releaseServer.await(5, TimeUnit.SECONDS); }
            // 捕获等待中断并恢复中断标志，使取消信号不会被测试代码吞掉。
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            finally { exchange.close(); }
        });
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var worker = Executors.newSingleThreadExecutor();
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        // 建立同步信号，控制并发请求在目标业务边界进入和释放。
        var finished = new CountDownLatch(1);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 创建流式执行与超时控制服务，保存本步骤需要的状态或隔离测试对象。
            var executions = new RagStreamExecutionService(worker, scheduler,
                    // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                    new RagStreamExecutionProperties(Duration.ofMillis(750), 1, 1));
            // 启动受执行时限控制的流式任务并保留句柄，后续核对超时取消与线程释放。
            var handle = executions.start((token, sink) -> {
                // 调用场景业务接口并保存结果供后续验证。
                try { chat(0).stream(REQUEST, delta -> token.throwIfCancelled()); }
                // 在异常与正常结束时都执行必要的资源释放或状态复位。
                finally { finished.countDown(); }
            }, event -> { });
            // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
            assertThat(headersSent.await(5, TimeUnit.SECONDS)).isTrue();
            // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
            assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue();
            // 核对本次流式执行句柄的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(handle.isCancelled()).isTrue();
            // 核对任务执行器与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(worker.submit(() -> "worker-reused").get(2, TimeUnit.SECONDS)).isEqualTo("worker-reused");
            // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
            assertThat(calls.get()).isEqualTo(1);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 释放同步信号，让等待中的请求或断言继续，固定并发场景的执行顺序。
            releaseServer.countDown();
            // 关闭测试创建的连接、线程或本地服务，释放本场景资源。
            worker.shutdownNow();
            // 关闭测试创建的连接、线程或本地服务，释放本场景资源。
            scheduler.shutdownNow();
        }
    }

    // 创建连接本地服务商的向量客户端，显式设置二维向量、超时及重试次数。
    private OpenAiCompatibleEmbeddingClient embeddings(int retries) {
        // 返回本场景构造的不可变输入或夹具，绑定当前用户、状态与依赖。
        return new OpenAiCompatibleEmbeddingClient(new EmbeddingProperties(baseUrl, "synthetic-placeholder",
                "text-embedding-v4", 2, Duration.ofSeconds(2), 10, retries), JSON, HttpClient.newHttpClient(), budget);
    }

    // 调用或构造聊天路径，验证模型响应、预算或配置在真实调用中的行为。
    private OpenAiCompatibleChatClient chat(int retries) {
        // 返回本场景构造的不可变输入或夹具，绑定当前用户、状态与依赖。
        return new OpenAiCompatibleChatClient(new ChatProperties(baseUrl, "synthetic-placeholder", "test-model",
                // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
                Duration.ofSeconds(2), retries, 64, 0), JSON, HttpClient.newHttpClient(), budget);
    }

    // 注册模拟服务商 HTTP 路由并统计调用次数，处理结束后关闭交换对象。
    private void context(String path, com.sun.net.httpserver.HttpHandler handler) {
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        server.createContext(path, exchange -> {
            // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
            calls.incrementAndGet();
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            try { handler.handle(exchange); } finally { exchange.close(); }
        });
    }

    // 按指定状态码、内容类型和字节内容返回模拟服务商响应。
    private void reply(HttpExchange exchange, int status, String type, String text) throws IOException {
        // 读取模拟服务实际收到的请求体，校验客户端载荷或记录提示词。
        exchange.getRequestBody().readAllBytes();
        // 把合成正文编码为指定字符集的字节，用于真实 HTTP 或对象存储读写。
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
        exchange.getResponseHeaders().set("Content-Type", type);
        // 发送模拟响应状态与长度；流式响应允许后续分段写出字节。
        exchange.sendResponseHeaders(status, bytes.length);
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try (var out = exchange.getResponseBody()) { out.write(bytes); }
    }
}
