// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.ChatClient;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.ChatProviderQuotaExhaustedException;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.ChatProviderUnavailableException;
// 引入统一模型调用预算或动态超时策略，约束实际供应商调用。
import com.example.smartmall.shared.model.ModelCallBudget;
// 引入统一模型调用预算或动态超时策略，约束实际供应商调用。
import com.example.smartmall.shared.model.ChatRequestTimeoutProvider;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入流读取及 I/O 异常处理，消费供应商 SSE 响应。
import java.io.IOException;
// 引入流读取及 I/O 异常处理，消费供应商 SSE 响应。
import java.io.InputStream;
// 引入流读取及 I/O 异常处理，消费供应商 SSE 响应。
import java.io.InputStreamReader;
// 引入流读取及 I/O 异常处理，消费供应商 SSE 响应。
import java.io.BufferedReader;
// 引入 URI 解析，验证并拼接供应商接口地址。
import java.net.URI;
// 引入 JDK HTTP 客户端、请求或响应类型，完成兼容聊天协议调用。
import java.net.http.HttpClient;
// 引入 JDK HTTP 客户端、请求或响应类型，完成兼容聊天协议调用。
import java.net.http.HttpRequest;
// 引入 JDK HTTP 客户端、请求或响应类型，完成兼容聊天协议调用。
import java.net.http.HttpResponse;
// 引入明确的字符/字节编码工具，稳定生成摘要或解码响应。
import java.nio.charset.StandardCharsets;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.ArrayList;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.List;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.Objects;
// 引入线程执行、调度、取消或原子状态能力，控制流式任务生命周期。
import java.util.concurrent.CancellationException;
// 引入增量接收回调，把解析到的模型内容交给上层流处理。
import java.util.function.Consumer;
// 标记由 Spring 选择的依赖注入构造器。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Component;

/** OpenAI-compatible Chat adapter. It never logs or retains provider payloads. */
// 注册为 Spring 组件，由容器管理并注入调用方。
@Component
// 适配 OpenAI 兼容聊天接口，统一请求预算、重试、取消以及有界 SSE 解析。
public class OpenAiCompatibleChatClient implements ChatClient {

    // 保留本适配器所需的已校验配置。
    private final ChatProperties properties;
    // 编码聊天请求并解析供应商 JSON 响应。
    private final ObjectMapper objectMapper;
    // 实际发送兼容聊天 HTTP 请求的客户端，可由构造器注入供替换。
    private final HttpClient httpClient;
    // 模型调用计数器，每次真实 HTTP 尝试之前扣减额度。
    private final ModelCallBudget budget;
    // 动态提供当前聊天请求超时，保证请求使用现行超时策略。
    private final ChatRequestTimeoutProvider timeouts;

    // 组装聊天配置、JSON 编码器、HTTP 客户端、调用预算与超时策略；兼容构造器委托到完整构造器。
    public OpenAiCompatibleChatClient(ChatProperties properties, ObjectMapper objectMapper, ModelCallBudget budget) {
        // 兼容构造器自行创建 JDK 客户端，连接超时使用配置值。
        this(properties, objectMapper, HttpClient.newBuilder()
                // 设置连接建立超时后委托可注入客户端的构造器。
                .connectTimeout(properties.requestTimeout()).build(), budget);
    }

    // 指定生产环境使用的依赖注入构造器。
    @Autowired
    // 组装聊天配置、JSON 编码器、HTTP 客户端、调用预算与超时策略；兼容构造器委托到完整构造器。
    public OpenAiCompatibleChatClient(ChatProperties properties, ObjectMapper objectMapper,
            // 生产构造器注入预算和动态请求超时提供器。
            ModelCallBudget budget, ChatRequestTimeoutProvider timeouts) {
        // 创建带连接超时的默认 HTTP 客户端，交给完整构造器。
        this(properties, objectMapper, HttpClient.newBuilder()
                // 连接超时来自静态配置，请求超时由注入的 timeouts 动态提供。
                .connectTimeout(properties.requestTimeout()).build(), budget, timeouts);
    }

    // 组装聊天配置、JSON 编码器、HTTP 客户端、调用预算与超时策略；兼容构造器委托到完整构造器。
    public OpenAiCompatibleChatClient(ChatProperties properties, ObjectMapper objectMapper,
            // 允许测试或调用方替换 HTTP 客户端，并注入调用预算。
            HttpClient httpClient, ModelCallBudget budget) {
        // 未注入动态提供器时，用配置 requestTimeout 作为请求超时。
        this(properties, objectMapper, httpClient, budget, properties::requestTimeout);
    }

    // 组装聊天配置、JSON 编码器、HTTP 客户端、调用预算与超时策略；兼容构造器委托到完整构造器。
    public OpenAiCompatibleChatClient(ChatProperties properties, ObjectMapper objectMapper,
            // 完整构造器同时接受网络客户端、调用预算与超时策略。
            HttpClient httpClient, ModelCallBudget budget, ChatRequestTimeoutProvider timeouts) {
        // 保存构造参数：保留本适配器所需的已校验配置。
        this.properties = Objects.requireNonNull(properties, "properties");
        // 保存构造参数：编码聊天请求并解析供应商 JSON 响应。
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
        // 保存构造参数：实际发送兼容聊天 HTTP 请求的客户端，可由构造器注入供替换。
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
        // 保存构造参数：模型调用计数器，每次真实 HTTP 尝试之前扣减额度。
        this.budget = Objects.requireNonNull(budget, "budget");
        // 保存构造参数：动态提供当前聊天请求超时，保证请求使用现行超时策略。
        this.timeouts = Objects.requireNonNull(timeouts, "timeouts");
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 校验请求后执行非流式生成，仅重试可恢复网络错误或供应商过载，单独上抛额度耗尽。
    public ChatCompletion complete(ChatRequest request) {
        // 在读取请求参数或调用供应商之前拒绝空请求。
        validateRequest(request);
        // 要求供应商连接信息完整，缺配置时提前返回不可用错误。
        ensureConfigured();
        // 首次调用加配置次数的重试；每次实际请求分别消耗预算。
        for (int attempt = 0; attempt <= properties.maxRetries(); attempt++) {
            try {
                // 发送非流式请求，获得状态码和完整响应正文。
                HttpResponse<String> response = sendCompletion(request, false);
                // 明确的供应商额度耗尽单独上抛，避免无效重试。
                if (isQuota(response.statusCode(), response.body())) throw new ChatProviderQuotaExhaustedException();
                // 429 或 5xx 允许在剩余重试次数内重试。
                if (retryable(response.statusCode())) {
                    // 尚有重试次数时先退避，再重新请求。
                    if (attempt < properties.maxRetries()) {
                        // 按当前尝试次数等待退避时间，并响应取消中断。
                        sleep(attempt);
                        // 继续下一次请求尝试，不解析当前错误响应。
                        continue;
                    }
                    // 供应商持续过载且重试已用尽，返回暂时不可用。
                    throw new ChatProviderUnavailableException();
                }
                // 非重试响应仍要检查非 2xx 拒绝及额度错误。
                handleRejected(response.statusCode(), response.body());
                // 解析并返回首个候选正文、结束原因及 token 用量。
                return parseCompletion(response.body());
            // 发送阶段的 I/O 故障可按相同次数限制重新请求。
            } catch (RetryableTransportException exception) {
                // 重试次数已用尽，向上报告供应商暂时不可用。
                if (attempt >= properties.maxRetries()) {
                    // 传输失败超过重试限制，返回暂时不可用。
                    throw new ChatProviderUnavailableException();
                }
                // 按当前尝试次数等待退避时间，并响应取消中断。
                sleep(attempt);
            }
        }
        // 防御性兜底：循环结束仍未返回结果时报告供应商不可用。
        throw new ChatProviderUnavailableException();
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 以 SSE 获取增量结果；连接阶段可重试，开始消费后由流解析器直接传递失败。
    public void stream(ChatRequest request, Consumer<ChatDelta> sink) {
        // 在读取请求参数或调用供应商之前拒绝空请求。
        validateRequest(request);
        // 流式调用必须有增量接收器，否则无法消费模型事件。
        Objects.requireNonNull(sink, "sink");
        // 要求供应商连接信息完整，缺配置时提前返回不可用错误。
        ensureConfigured();
        // 首次调用加配置次数的重试；每次实际请求分别消耗预算。
        for (int attempt = 0; attempt <= properties.maxRetries(); attempt++) {
            try {
                // 先获得流式 HTTP 响应，成功后再逐行消费响应体。
                HttpResponse<InputStream> response = sendStream(request);
                // 非 2xx 先关闭并检查错误响应，不把错误正文当作 SSE。
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    // 限量读取并关闭错误流，额度或不可重试错误会直接抛出。
                    rejectStreamResponse(response);
                    // 尚有重试次数时先退避，再重新请求。
                    if (attempt < properties.maxRetries()) {
                        // 按当前尝试次数等待退避时间，并响应取消中断。
                        sleep(attempt);
                        // 连接未成功且允许重试，重新发起流式请求。
                        continue;
                    }
                    // 流式连接在重试次数耗尽后仍失败，报告供应商不可用。
                    throw new ChatProviderUnavailableException();
                }
                // 把 SSE 增量按顺序传给 sink；消费阶段失败不会重放已有输出。
                consumeStream(response.body(), sink);
                // 流已正常消费结束，停止方法，不再启动重试。
                return;
            // 发送阶段的 I/O 故障可按相同次数限制重新请求。
            } catch (RetryableTransportException exception) {
                // 重试次数已用尽，向上报告供应商暂时不可用。
                if (attempt >= properties.maxRetries()) {
                    // 流式发送阶段的可恢复故障次数已耗尽。
                    throw new ChatProviderUnavailableException();
                }
                // 按当前尝试次数等待退避时间，并响应取消中断。
                sleep(attempt);
            }
        }
        // 所有尝试均未产生成功流时，返回供应商不可用。
        throw new ChatProviderUnavailableException();
    }

    // 先消耗 CHAT 调用预算，再同步发送 JSON 请求；网络故障可重试，中断转换为取消。
    private HttpResponse<String> sendCompletion(ChatRequest request, boolean stream) {
        // 按调用方式构造 HTTP 请求，包含当前动态超时与鉴权。
        HttpRequest httpRequest = buildRequest(request, stream);
        // 每次真实网络尝试前消耗聊天调用预算，重试也计费。
        budget.consume(ModelCallBudget.Kind.CHAT);
        try {
            // 同步获取完整响应正文供普通 JSON 解析。
            return httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        // 网络读取或 JSON 解析 I/O 失败按本方法定义的错误边界转换。
        } catch (IOException exception) {
            // 把发送阶段 I/O 故障转换为内部可重试标记，不暴露供应商载荷。
            throw new RetryableTransportException();
        // 请求或退避被中断时按取消处理，不继续重试。
        } catch (InterruptedException exception) {
            // 恢复中断标志，让上层仍能感知取消。
            Thread.currentThread().interrupt();
            // 将网络等待中断转换为明确的聊天请求取消。
            throw new CancellationException("Chat request was cancelled.");
        }
    }

    // 先消耗 CHAT 调用预算，再取得流式响应体；网络故障可重试，中断转换为取消。
    private HttpResponse<InputStream> sendStream(ChatRequest request) {
        // 构造 stream=true 的请求，要求供应商返回 SSE。
        HttpRequest httpRequest = buildRequest(request, true);
        // 每次真实网络尝试前消耗聊天调用预算，重试也计费。
        budget.consume(ModelCallBudget.Kind.CHAT);
        try {
            // 同步获取响应头和输入流，后续由 SSE 消费器读取正文。
            return httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofInputStream());
        // 网络读取或 JSON 解析 I/O 失败按本方法定义的错误边界转换。
        } catch (IOException exception) {
            // 把发送阶段 I/O 故障转换为内部可重试标记，不暴露供应商载荷。
            throw new RetryableTransportException();
        // 请求或退避被中断时按取消处理，不继续重试。
        } catch (InterruptedException exception) {
            // 恢复中断标志，让上层仍能感知取消。
            Thread.currentThread().interrupt();
            // 流连接等待被中断时报告取消，避免继续消耗预算重试。
            throw new CancellationException("Chat request was cancelled.");
        }
    }

    // 按请求中的消息、温度与 token 上限构造兼容 JSON，附鉴权及当前动态超时。
    private HttpRequest buildRequest(ChatRequest request, boolean stream) {
        // 构造兼容聊天 JSON 根对象，所有内容由 Jackson 编码。
        String payload = objectMapper.createObjectNode()
                // 指定配置的供应商模型名称。
                .put("model", properties.modelName())
                // 标明本次请求是否需要 SSE 增量响应。
                .put("stream", stream)
                // 使用本次领域请求给出的生成温度。
                .put("temperature", request.temperature())
                // 使用本次领域请求的输出 token 上限。
                .put("max_tokens", request.maxTokens())
                // 按原消息顺序编码角色与正文列表。
                .set("messages", objectMapper.valueToTree(request.messages().stream()
                        // 仅向供应商发送协议要求的 role 和 content。
                        .map(message -> java.util.Map.of("role", message.role(), "content", message.content()))
                        // 将消息流收集为数组交给 Jackson 序列化。
                        .toList()))
                // 将构造完成的 JSON 节点编码为 HTTP 正文字符串。
                .toString();
        // 先验证并拼接供应商地址，再创建 POST 请求。
        return HttpRequest.newBuilder(endpoint())
                // 读取当前生效的请求超时策略。
                .timeout(timeouts.current())
                // 通过 Bearer 请求头传递配置密钥，不记录到日志。
                .header("Authorization", "Bearer " + properties.apiKey())
                // 声明请求正文采用 JSON 编码。
                .header("Content-Type", "application/json")
                // 流式接收 SSE，普通调用接收 JSON。
                .header("Accept", stream ? "text/event-stream" : "application/json")
                // 将已编码 JSON 作为 POST 请求正文。
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                // 完成不可变 HTTP 请求构造。
                .build();
    }

    // 读取首个候选的正文、结束原因和 token 使用量，并限制正文最大字符数。
    private ChatCompletion parseCompletion(String body) {
        // 要求普通响应为合法 JSON 对象。
        JsonNode root = readJson(body, "Chat provider response is invalid JSON.");
        // 校验并取得供应商的第一候选。
        JsonNode choice = firstChoice(root);
        // 普通响应只接受文本正文，缺失或其他类型使用空串。
        String text = choice.path("message").path("content").isTextual()
                // 读取首候选 message.content 的文本值。
                ? choice.path("message").path("content").textValue() : "";
        // 提取文本结束原因，缺失或非文本时使用空串。
        String finish = choice.path("finish_reason").isTextual()
                // 读取合法的结束原因文本。
                ? choice.path("finish_reason").textValue() : "";
        // 正文不得为空值或超过 50000 字符。
        if (text == null || text.length() > 50_000) {
            // 拒绝空值或超过约定长度的完整回答正文。
            throw new IllegalStateException("Chat provider returned an invalid completion.");
        }
        // 封装正文、结束原因与用量，供上层落库和统计。
        return new ChatCompletion(text, finish, usage(root.path("usage")));
    }

    // 关闭失败响应体，限量读取 4xx 错误以识别额度耗尽，其余按状态判断是否允许重试。
    private void rejectStreamResponse(HttpResponse<InputStream> response) {
        // 默认不保留供应商错误正文，仅有界读取特定 4xx 以识别额度。
        String error = null;
        // 无论解析是否成功都关闭失败响应体，释放 HTTP 连接资源。
        try (InputStream body = response.body()) {
            // 仅 4xx 错误正文可能用于额度识别，其他状态不读取载荷。
            if (response.statusCode() >= 400 && response.statusCode() < 500 && body != null) {
                // 最多读取上限加一个字节，用于判断正文是否超过 16 KiB。
                byte[] bytes = body.readNBytes(16_385);
                // 只有未超长的错误正文才按 UTF-8 解码供额度识别。
                if (bytes.length <= 16_384) error = new String(bytes, StandardCharsets.UTF_8);
            }
        // 网络读取或 JSON 解析 I/O 失败按本方法定义的错误边界转换。
        } catch (IOException exception) {
            // 已有取消中断时保留取消语义，不误报供应商网络故障。
            if (Thread.currentThread().isInterrupted()) throw new CancellationException("Chat stream was cancelled.");
            // 读取错误响应体失败且非取消时，报告供应商不可用。
            throw new ChatProviderUnavailableException();
        }
        // 将已识别的供应商额度耗尽转换为专用异常。
        if (isQuota(response.statusCode(), error)) throw new ChatProviderQuotaExhaustedException();
        // 只有 429/5xx 留给调用层重试，其他拒绝立即失败。
        if (!retryable(response.statusCode())) handleRejected(response.statusCode(), null);
    }

    // 有界逐行解析 data 事件，转发增量及用量；只有收到 [DONE] 才认定流正常完成。
    private void consumeStream(InputStream body, Consumer<ChatDelta> sink) {
        // 成功的 SSE 响应必须提供输入流。
        Objects.requireNonNull(body, "body");
        // 按 UTF-8 读取 SSE，作用域结束时自动关闭响应流。
        try (var lines = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            // 记录是否收到协议规定的 [DONE] 终止事件。
            boolean done = false;
            // 累计所有响应行，限制异常或无效行的总量。
            int lineCount = 0;
            // 累计实际输出字符数，限制供应商总输出。
            int outputCharacters = 0;
            // 使用有界读取器逐行消费，避免超长单行造成资源风险。
            for (String line = boundedLine(lines); line != null; line = boundedLine(lines)) {
                // 所有行合计最多 20000 行，超出直接中止。
                if (++lineCount > 20_000) throw new ChatProviderUnavailableException();
                // 忽略 SSE 中非 data 行，例如注释或事件元信息。
                if (!line.startsWith("data:")) {
                    // 跳过非 data 行，继续读取 SSE 载荷。
                    continue;
                }
                // 取出 data 前缀后的载荷并去除两侧空白。
                String data = line.substring(5).trim();
                // 空 data 行不包含可解析的模型增量，跳过。
                if (data.isEmpty()) {
                    // 空 data 载荷不构成 JSON 事件，继续读取。
                    continue;
                }
                // 收到兼容协议终止标志，向上层发送终结增量。
                if ("[DONE]".equals(data)) {
                    // 发送空文本的完成信号，避免把协议标记写入回答正文。
                    sink.accept(new ChatDelta("", true, "", ChatClient.Usage.empty()));
                    // 记下正常终结，后续无需再读取响应流。
                    done = true;
                    // 正常终止标记已到达，退出 SSE 读取循环。
                    break;
                }
                // 把非终结 data 载荷解析为合法 JSON 对象。
                JsonNode root = readJson(data, "Chat provider stream event is invalid.");
                // 部分供应商单独发送空候选数组加 usage 的统计事件。
                if (root.path("choices").isArray() && root.path("choices").isEmpty()
                        // 只有 usage 为对象时才按纯统计事件处理。
                        && root.path("usage").isObject()) {
                    // 转发无文本的 token 用量增量，不标记为已完成。
                    sink.accept(new ChatDelta("", false, "", usage(root.path("usage"))));
                    // 纯用量事件转发后继续等待正文或 DONE。
                    continue;
                }
                // 校验并取得供应商的第一候选。
                JsonNode choice = firstChoice(root);
                // 读取 delta.content 文本，非文本或缺失时使用空串。
                String text = choice.path("delta").path("content").isTextual()
                        // 提取首候选增量中的正文片段。
                        ? choice.path("delta").path("content").textValue() : "";
                // 提取文本结束原因，缺失或非文本时使用空串。
                String finish = choice.path("finish_reason").isTextual()
                        // 读取合法的结束原因文本。
                        ? choice.path("finish_reason").textValue() : "";
                // 将本片段长度纳入流式总输出计数。
                outputCharacters += text.length();
                // 总输出超过 50000 字符时中止，防止无限流。
                if (outputCharacters > 50_000) throw new ChatProviderUnavailableException();
                // 转发本次正文片段、结束原因与可能携带的 token 统计。
                sink.accept(new ChatDelta(text, false, finish, usage(root.path("usage"))));
            }
            // 输入流结束但未见 [DONE]，不能把截断回答当成成功完成。
            if (!done) {
                // 缺少 DONE 的提前断流按供应商不可用处理，避免把截断文本当成功回答。
                throw new ChatProviderUnavailableException("CHAT_PROVIDER_UNAVAILABLE: Chat stream ended without completion.");
            }
        // 保留已有取消或供应商不可用异常的语义。
        } catch (CancellationException | ChatProviderUnavailableException exception) {
            // 取消或已归类的供应商异常原样传给上层。
            throw exception;
        // 网络读取或 JSON 解析 I/O 失败按本方法定义的错误边界转换。
        } catch (IOException exception) {
            // 已有取消中断时保留取消语义，不误报供应商网络故障。
            if (Thread.currentThread().isInterrupted()) throw new CancellationException("Chat stream was cancelled.");
            // 读取正文 I/O 失败且非中断时统一报告供应商不可用。
            throw new ChatProviderUnavailableException();
        // 其余解析或接收器运行时异常统一转换为供应商不可用。
        } catch (RuntimeException exception) {
            // 其他运行时解析或回调错误同样报告供应商不可用。
            throw new ChatProviderUnavailableException();
        }
    }

    // 逐字符读取一行，限制单行长度并响应中断，防止供应商发送超大无换行数据。
    private String boundedLine(BufferedReader reader) throws IOException {
        // 暂存当前行，读取过程中持续执行长度上限检查。
        StringBuilder line = new StringBuilder();
        // 保存单次 reader.read 返回的字符或 EOF 标记。
        int value;
        // 逐字符读取直到换行或流结束，避免无界 readLine。
        while ((value = reader.read()) != -1) {
            // 已有取消中断时保留取消语义，不误报供应商网络故障。
            if (Thread.currentThread().isInterrupted()) throw new CancellationException("Chat stream was cancelled.");
            // 换行标志当前 SSE 行结束。
            if (value == '\n') break;
            // 单行达到 65536 字符仍未结束时中止读取。
            if (line.length() >= 65_536) throw new ChatProviderUnavailableException();
            // 将当前字符加入受限行缓冲。
            line.append((char) value);
        }
        // 只有在未读到任何字符且已经 EOF 时返回 null，否则返回最后一行。
        return value == -1 && line.isEmpty() ? null : line.toString();
    }

    // 要求 choices 为非空数组且首项为对象，返回唯一使用的第一候选。
    private JsonNode firstChoice(JsonNode root) {
        // 从根对象取得候选数组，根缺失时交给统一检查。
        JsonNode choices = root == null ? null : root.get("choices");
        // 候选列表必须是非空数组且第一项为对象。
        if (choices == null || !choices.isArray() || choices.isEmpty() || !choices.get(0).isObject()) {
            // 候选数组缺失、为空或结构错误时拒绝供应商响应。
            throw new IllegalStateException("Chat provider response has no valid choice.");
        }
        // 仅使用兼容接口的首个候选。
        return choices.get(0);
    }

    // 将供应商 token 统计映射为领域用量，缺失或非对象时使用零用量。
    private ChatClient.Usage usage(JsonNode usage) {
        // 缺失或格式不对的用量对象按零统计处理。
        if (usage == null || !usage.isObject()) {
            // 返回输入、输出、总量都为零的默认 token 统计。
            return ChatClient.Usage.empty();
        }
        // 分别读取并规范化 prompt、completion 和 total token 数。
        return new ChatClient.Usage(nonNegativeInt(usage, "prompt_tokens"),
                // 输出 token 与总 token 同样必须是 int 范围内的非负整数。
                nonNegativeInt(usage, "completion_tokens"), nonNegativeInt(usage, "total_tokens"));
    }

    // 仅接受可转换为 int 的非负整数统计值，其余字段按零处理。
    private int nonNegativeInt(JsonNode node, String field) {
        // 按字段名读取供应商 token 统计。
        JsonNode value = node.get(field);
        // 只接受整数类型且可无损转为 int 的统计。
        return value != null && value.isIntegralNumber() && value.canConvertToInt()
                // 负统计或不合法类型返回零，合法值原样返回。
                && value.intValue() >= 0 ? value.intValue() : 0;
    }

    // 将正文解析为 JSON 对象；空值、非对象或无效 JSON 统一抛出调用方指定的错误。
    private JsonNode readJson(String body, String message) {
        try {
            // 空正文不交给解析器，其余解析为 JSON 树。
            JsonNode root = body == null ? null : objectMapper.readTree(body);
            // 响应必须是 JSON 对象，拒绝空值、数组和标量。
            if (root == null || !root.isObject()) {
                // JSON 根不是对象时使用调用方给出的诊断消息。
                throw new IllegalStateException(message);
            }
            // 返回通过对象类型核验的 JSON 根节点。
            return root;
        // 网络读取或 JSON 解析 I/O 失败按本方法定义的错误边界转换。
        } catch (IOException exception) {
            // JSON 语法读取失败使用同样的受控诊断，不泄露原始正文。
            throw new IllegalStateException(message);
        }
    }

    // 放行 2xx；额度耗尽抛专用异常，其余拒绝响应报协议错误。
    private void handleRejected(int status, String body) {
        // 2xx 响应无需处理为供应商拒绝。
        if (status >= 200 && status < 300) {
            // 成功状态码直接放行。
            return;
        }
        // 在普通拒绝响应中继续识别供应商额度耗尽。
        if (isQuota(status, body)) {
            // 抛出额度耗尽专用异常，让上层区分预算类故障。
            throw new ChatProviderQuotaExhaustedException();
        }
        // 其余供应商拒绝属于不可重试协议错误。
        throw new IllegalStateException("Chat provider rejected the request.");
    }

    // 仅检查有正文的 4xx 响应，识别嵌套或顶层额度错误码。
    private boolean isQuota(int status, String body) {
        // 额度错误只从有正文的 4xx 响应中识别。
        if (status < 400 || status >= 500 || body == null) {
            // 非 4xx 或无正文无法判定额度耗尽。
            return false;
        }
        try {
            // 临时解析错误正文，不保存也不记录供应商载荷。
            JsonNode root = objectMapper.readTree(body);
            // 先检查 error.code 路径的额度错误码。
            return quotaCode(root == null ? null : root.path("error").path("code"))
                    // 再兼容顶层 code 字段，两种形式任一匹配即可。
                    || quotaCode(root == null ? null : root.path("code"));
        // 网络读取或 JSON 解析 I/O 失败按本方法定义的错误边界转换。
        } catch (IOException exception) {
            // 错误正文不可解析时只认定未匹配额度错误，交给普通拒绝处理。
            return false;
        }
    }

    // 只把两个明确的文本错误码识别为供应商额度耗尽。
    private boolean quotaCode(JsonNode code) {
        // 错误码必须为文本，不能把其他类型误判为额度不足。
        return code != null && code.isTextual()
                // 匹配供应商免费额度耗尽的明确错误码。
                && ("AllocationQuota.FreeTierOnly".equals(code.textValue())
                // 同时兼容 OpenAI 风格的 insufficient_quota。
                || "insufficient_quota".equals(code.textValue()));
    }

    // 429 及 5xx 视为可恢复的供应商故障，其他状态不自动重试。
    private boolean retryable(int status) {
        // 仅请求过多和 5xx 服务错误允许自动重试。
        return status == 429 || status >= 500 && status <= 599;
    }

    // 在发起网络调用前要求地址、密钥和模型名称全部配置。
    private void ensureConfigured() {
        // 供应商地址、密钥或模型任一缺失都不可发起调用。
        if (!properties.configured()) {
            // 缺少供应商配置时返回明确不可用错误。
            throw new ChatProviderUnavailableException(
                    // 错误只说明配置未完成，不输出地址或密钥。
                    "CHAT_PROVIDER_UNAVAILABLE: Chat provider is not configured.");
        }
    }

    // 拒绝空聊天请求，避免后续构造网络载荷时发生隐式空指针。
    private void validateRequest(ChatRequest request) {
        // 显式拒绝空领域请求。
        if (request == null) {
            // 以参数错误明确拒绝空请求。
            throw new IllegalArgumentException("Chat request must not be null.");
        }
    }

    // 解析并限制供应商地址为 HTTPS 或回环 HTTP，拒绝身份信息、查询串与片段后拼接接口路径。
    private URI endpoint() {
        // 暂存经语法解析后的供应商基地址。
        URI base;
        try {
            // 去除地址末尾斜线再解析 URI，避免重复路径分隔符。
            base = URI.create(properties.baseUrl().replaceAll("/+$", ""));
        // 非法 URI 配置转为供应商不可用，避免继续发送请求。
        } catch (IllegalArgumentException exception) {
            // 供应商基地址语法无效时拒绝发送。
            throw new ChatProviderUnavailableException("CHAT_PROVIDER_UNAVAILABLE: Chat provider URL is invalid.");
        }
        // 取得主机名，用于协议与回环地址校验。
        String host = base.getHost();
        // 明文 HTTP 仅允许开发环境的回环主机。
        boolean localHttp = "http".equalsIgnoreCase(base.getScheme())
                // 允许 localhost 与 IPv4 回环地址。
                && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host)
                // 同时允许 IPv6 回环地址。
                || "[::1]".equals(host));
        // 拒绝缺少主机、内嵌账号或查询参数的供应商 URL。
        if (host == null || base.getUserInfo() != null || base.getQuery() != null
                // 地址不能包含片段标记。
                || base.getFragment() != null
                // 除回环 HTTP 外要求 HTTPS。
                || !("https".equalsIgnoreCase(base.getScheme()) || localHttp)) {
            // 地址安全边界不满足时报告供应商不可用。
            throw new ChatProviderUnavailableException(
                    // 错误说明只接受 HTTPS 或回环 HTTP。
                    "CHAT_PROVIDER_UNAVAILABLE: Chat provider requires HTTPS or loopback HTTP.");
        }
        // 在地址完成校验后转为字符串拼接标准接口路径。
        String value = base.toString();
        // 已含 /v1 时只追加聊天路径，否则补齐 /v1/chat/completions。
        return URI.create(value.endsWith("/v1") ? value + "/chat/completions"
                // 无 /v1 后缀的基地址使用完整兼容路径。
                : value + "/v1/chat/completions");
    }

    // 按尝试次数执行上限一秒的指数退避，中断时恢复标志并取消后续重试。
    private void sleep(int attempt) {
        try {
            // 重试间隔从 100 毫秒按二倍增长，最大不超过 1000 毫秒。
            Thread.sleep(Math.min(1_000L, 100L << attempt));
        // 请求或退避被中断时按取消处理，不继续重试。
        } catch (InterruptedException exception) {
            // 恢复中断标志，让上层仍能感知取消。
            Thread.currentThread().interrupt();
            // 退避等待被中断时取消重试，并保留中断状态。
            throw new CancellationException("Chat retry was cancelled.");
        }
    }

    // 内部标记发送阶段可重试的传输故障，不携带供应商原始响应。
    private static final class RetryableTransportException extends RuntimeException {
        // 为内部可重试传输异常声明稳定的 Java 序列化版本号。
        private static final long serialVersionUID = 1L;
    }
}
