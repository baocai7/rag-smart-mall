package com.example.smartmall.embedding.infrastructure;

// 引入 EmbeddingUnavailableException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.domain.EmbeddingUnavailableException;

// 引入 EmbeddingClient，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.domain.EmbeddingClient;
// 引入 EmbeddingDimensionMismatchException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
// 引入 EmbeddingQuotaExhaustedException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入 EmbeddingVector，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入 ModelCallBudget，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.model.ModelCallBudget;
// 引入 JsonNode，提供JSON 编解码与结构化数据处理。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper，提供JSON 编解码与结构化数据处理。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 IOException，提供时间、集合、数值或传输等基础类型。
import java.io.IOException;
// 引入 URI，提供时间、集合、数值或传输等基础类型。
import java.net.URI;
// 引入 HttpClient，提供时间、集合、数值或传输等基础类型。
import java.net.http.HttpClient;
// 引入 HttpRequest，提供时间、集合、数值或传输等基础类型。
import java.net.http.HttpRequest;
// 引入 HttpResponse，提供时间、集合、数值或传输等基础类型。
import java.net.http.HttpResponse;
// 引入 ArrayList，提供时间、集合、数值或传输等基础类型。
import java.util.ArrayList;
// 引入 Comparator，提供时间、集合、数值或传输等基础类型。
import java.util.Comparator;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Autowired，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Component，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.stereotype.Component;

/** OpenAI-compatible embedding adapter. Secrets and response bodies are never logged. */
// 注册可注入的模型适配器组件。
@Component
// 把批量文本转换为 OpenAI 兼容向量请求，约束模型预算、有限重试及响应协议。
public class OpenAiCompatibleEmbeddingClient implements EmbeddingClient {

    // 保存模型名、维数、超时及批量上限等配置。
    private final EmbeddingProperties properties;
    // 负责请求 JSON 编码和响应树解析。
    private final ObjectMapper objectMapper;
    // HTTP 传输依赖可注入替身，便于隔离网络测试。
    private final HttpClient httpClient;
    // 每次真实尝试前消耗全局模型调用预算。
    private final ModelCallBudget budget;

    // 标记 Spring 正式装配使用的构造器，注入受管理依赖。
    @Autowired
    // 注入配置、JSON 编解码器、调用预算；重载构造器允许替换 HTTP 传输。
    public OpenAiCompatibleEmbeddingClient(EmbeddingProperties properties, ObjectMapper objectMapper,
            ModelCallBudget budget) {
        // 生产构造器创建带连接超时的 HTTP 客户端，再复用完整构造器。
        this(properties, objectMapper, HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout()).build(), budget);
    }

    // 注入配置、JSON 编解码器、调用预算；重载构造器允许替换 HTTP 传输。
    public OpenAiCompatibleEmbeddingClient(EmbeddingProperties properties, ObjectMapper objectMapper,
            HttpClient httpClient, ModelCallBudget budget) {
        // 保留传入配置，后续请求与响应都按同一维数契约处理。
        this.properties = properties;
        // 保留 JSON 编解码依赖。
        this.objectMapper = objectMapper;
        // 保留传输依赖，用于发送请求。
        this.httpClient = httpClient;
        // 预算依赖不能为空，避免未计费尝试绕过调用上限。
        this.budget = java.util.Objects.requireNonNull(budget, "budget");
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 向调用方暴露已结合模型限制后的批大小。
    public int maxBatchSize() {
        // 使用配置校验后的批大小，调用方据此切批。
        return properties.maxBatchSize();
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 接收一批非空文本，完成校验、请求与向量排序后返回。
    public List<EmbeddingVector> embed(List<String> texts) {
        // 网络调用前检查文本条数和每条非空约束。
        validateInput(texts);
        // 配置不完整时就地失败，避免发送无效认证请求。
        if (!properties.configured()) {
            // 配置或地址未满足调用前提时抛出固定错误；详情由下一行说明。
            throw new IllegalStateException(
                    "Embedding provider is not configured; set base URL, API key and dimensions.");
        }
        // 复制输入以固定本批内容，再进入有限重试链路。
        return requestWithRetry(List.copyOf(texts));
    }

    // 为当前批固定端点；只对标记为暂时失败的错误重试。
    private List<EmbeddingVector> requestWithRetry(List<String> texts) {
        // 先校验并构造安全的 embeddings 地址。
        URI endpoint = endpoint();
        // 首次尝试加配置的额外重试次数，形成明确的调用上限。
        for (int attempt = 0; attempt <= properties.maxRetries(); attempt++) {
            try {
                // 一次请求成功即返回，不继续消耗预算。
                return request(texts, endpoint);
            // 仅捕获网络或暂时服务错误；协议、维数、额度错误直接向外传播。
            } catch (RetryableEmbeddingException exception) {
                // 还有下一次机会才退避等待，最后一次失败后不再等待。
                if (attempt < properties.maxRetries()) {
                    // 采用指数递增且有上限的退避时长，降低持续故障时的请求频率。
                    sleep(attempt);
                }
            }
        }
        // 所有暂时失败机会用尽，向上返回脱敏的不可用异常。
        throw new EmbeddingUnavailableException();
    }

    // 发送单次向量请求；texts 提供输入，endpoint 已通过安全校验。
    private List<EmbeddingVector> request(List<String> texts, URI endpoint) {
        // 请求 JSON 显式携带模型、维数和按原序排列的文本输入。
        String payload = objectMapper.createObjectNode()
                // 使用配置的模型名称选择向量模型。
                .put("model", properties.modelName())
                // 显式指定维数，确保返回数据与索引契约一致。
                .put("dimensions", properties.dimensions())
                // 将整批文本序列化成 JSON 输入数组。
                .set("input", objectMapper.valueToTree(texts)).toString();
        // 为本批创建受超时约束的 POST 请求。
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                // 每次尝试都受配置的请求超时限制。
                .timeout(properties.requestTimeout())
                // 通过请求头携带 Bearer 认证，避免密钥出现在 URL 中。
                .header("Authorization", "Bearer " + properties.apiKey())
                // 声明请求正文为 JSON。
                .header("Content-Type", "application/json")
                // 将编码后的模型参数作为 POST 正文发送。
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                // 固化请求对象，供下一步传输使用。
                .build();
        // 保存供应商返回的状态码与字符串响应体。
        HttpResponse<String> response;
        // 在 HTTP 发送前计入向量调用预算，重试也逐次计数。
        budget.consume(ModelCallBudget.Kind.EMBEDDING);
        try {
            // 同步发送请求并读取响应体，网络异常按下方规则处理。
            response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString());
        // 网络传输异常可能携带敏感内容，因此改用固定文本的可重试异常。
        } catch (IOException exception) {
            // Transport diagnostics may contain credentials or provider content.
            // 隐藏原始传输原因，允许在当前重试预算内再次尝试。
            throw new RetryableEmbeddingException("Embedding provider request failed.");
        // 线程中断表示调用应停止，不能当作普通网络错误继续重试。
        } catch (InterruptedException exception) {
            // 恢复中断标记，让上层线程调度仍可感知取消。
            Thread.currentThread().interrupt();
            // 用固定说明终止本次向量化。
            throw new IllegalStateException("Embedding request was interrupted.");
        }
        // 优先识别 4xx 中的额度耗尽语义，避免把额度问题当作限流重试。
        if (response.statusCode() >= 400 && response.statusCode() < 500
                && isQuotaExhausted(response.body())) {
            // 额度不足直接抛稳定异常，不保留原始响应体。
            throw new EmbeddingQuotaExhaustedException();
        }
        // 普通 429 限流和 5xx 服务错误允许有限重试。
        if (response.statusCode() == 429
                || (response.statusCode() >= 500 && response.statusCode() <= 599)) {
            // 把暂时 HTTP 故障归类到可重试分支。
            throw new RetryableEmbeddingException("Embedding provider is temporarily unavailable.");
        }
        // 其余非成功状态视为请求被拒绝，不做无效重试。
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            // 对外只描述请求失败，不暴露供应商错误正文。
            throw new IllegalStateException("Embedding provider rejected the request.");
        }
        // 成功响应还需验证条数、索引与维数，不能仅相信 HTTP 200。
        return parseResponse(response.body(), texts.size());
    }

    // 从标准 error.code 或顶层 code 检测已知额度错误。
    private boolean isQuotaExhausted(String body) {
        try {
            // 空响应体按无 JSON 处理，其他内容解析为 JSON 树。
            JsonNode root = body == null ? null : objectMapper.readTree(body);
            // 没有响应对象就无法识别额度错误。
            if (root == null) { return false; }
            // 同时兼容嵌套和顶层额度错误码。
            return quotaCode(root.path("error").path("code")) || quotaCode(root.path("code"));
        // 额度错误正文无法解析时不认定为额度耗尽；此处不是 HTTP 传输失败。
        } catch (IOException exception) {
            // 无法解析为已知额度语义时返回否，交由状态码逻辑处理。
            return false;
        }
    }

    // 只接受两个已知文本错误码，避免任意正文被误判为额度不足。
    private boolean quotaCode(JsonNode code) {
        // 识别免费额度耗尽或 insufficient_quota，不保存其他响应信息。
        return code.isTextual() && ("AllocationQuota.FreeTierOnly".equals(code.textValue())
                || "insufficient_quota".equals(code.textValue()));
    }

    // 校验成功响应的完整协议，expectedCount 对应输入文本数量。
    private List<EmbeddingVector> parseResponse(String body, int expectedCount) {
        // 保存解析后的根节点，以便统一验证 data 数组。
        JsonNode root;
        try {
            // 响应体为空时保留空节点，否则解析 JSON。
            root = body == null ? null : objectMapper.readTree(body);
        // 成功响应无法解析为 JSON 是协议错误，不能通过网络重试恢复此类输出。
        } catch (IOException exception) {
            // Invalid JSON is a protocol failure, not a retryable network failure.
            // JSON 格式错误属于协议失败，直接拒绝且不重试。
            throw new IllegalStateException("Embedding provider response is invalid JSON.");
        }
        // 提取 data 数组；根为空时保持空值供下一步拒绝。
        JsonNode data = root == null ? null : root.get("data");
        // 返回条数必须等于输入条数，且 data 必须是数组。
        if (data == null || !data.isArray() || data.size() != expectedCount) {
            // 拒绝缺失或数量不匹配的向量结果。
            throw new IllegalStateException("Embedding provider returned an unexpected data array.");
        }
        // 按供应商输出逐项收集通过校验的向量。
        List<EmbeddingVector> vectors = new ArrayList<>();
        // 记录批内索引是否已经出现，避免重复结果覆盖文本关联。
        boolean[] seen = new boolean[expectedCount];
        // 逐个校验响应项，任何异常项都会使整批失败。
        for (JsonNode item : data) {
            // 读取供应商声明的原输入索引。
            JsonNode indexNode = item.path("index");
            // 索引必须是可无损转换为 int 的整数。
            if (!indexNode.isIntegralNumber() || !indexNode.canConvertToInt()) {
                // 拒绝字符串、小数、缺失或越界整数索引。
                throw new IllegalStateException("Embedding provider response index is invalid.");
            }
            // 完成类型检查后才转为 Java 整数。
            int index = indexNode.intValue();
            // 读取该条结果的 embedding 数组。
            JsonNode values = item.path("embedding");
            // 索引必须落在输入范围且不重复；向量内容必须为数组。
            if (index < 0 || index >= expectedCount || seen[index] || !values.isArray()) {
                // 拒绝无法可靠对应输入文本的响应项。
                throw new IllegalStateException("Embedding provider response item is invalid.");
            }
            // 标记该输入已获得向量，后续重复索引将被拒绝。
            seen[index] = true;
            // 每条向量长度必须符合配置的索引维数。
            if (values.size() != properties.dimensions()) {
                // 返回维数不符时专门报错，不继续写入向量索引。
                throw new EmbeddingDimensionMismatchException(
                        "Embedding provider returned a vector with an unexpected dimension.");
            }
            // 按正确维数预分配数值列表。
            List<Double> numbers = new ArrayList<>(values.size());
            // 对向量中的每一个坐标检查数值有效性。
            for (JsonNode value : values) {
                // 禁止非数值和转换后无穷大的坐标。
                if (!value.isNumber() || !Double.isFinite(value.doubleValue())) {
                    // 拒绝不能参与稳定相似度计算的坐标值。
                    throw new IllegalStateException("Embedding provider returned an invalid numeric value.");
                }
                // 收集通过有限数值检查的坐标。
                numbers.add(value.doubleValue());
            }
            // 把原输入索引与完整向量绑定，保留文本对应关系。
            vectors.add(new EmbeddingVector(index, numbers));
        }
        // 即使供应商乱序返回，也按输入索引恢复顺序。
        vectors.sort(Comparator.comparingInt(EmbeddingVector::index));
        // 返回不可变批结果，防止调用方修改已校验内容。
        return List.copyOf(vectors);
    }

    // 只允许 HTTPS 或回环 HTTP，并补齐 /v1/embeddings 路径。
    private URI endpoint() {
        // 去除末尾斜杠，避免补路径时出现重复分隔符。
        String base = properties.baseUrl().replaceAll("/+$", "");
        // 暂存解析出的基础 URI 供安全检查。
        URI uri;
        try {
            // 按 URI 语法解析配置地址。
            uri = URI.create(base);
        // 地址格式错误时给固定说明，不将包含敏感内容的原 URL 带出。
        } catch (IllegalArgumentException exception) {
            // 拒绝无法解析的基础地址。
            throw new IllegalStateException("Embedding provider base URL is invalid.");
        }
        // 取出主机部分以限制非 HTTPS 访问范围。
        String host = uri.getHost();
        // 只有 localhost、IPv4/IPv6 回环可使用 HTTP，支持本地开发替身。
        boolean localHttp = "http".equalsIgnoreCase(uri.getScheme())
                && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host)
                    || "[::1]".equals(host));
        // 拒绝无主机、URL 内凭证、查询参数、片段以及非安全协议。
        if (host == null || uri.getUserInfo() != null || uri.getQuery() != null
                || uri.getFragment() != null
                || !("https".equalsIgnoreCase(uri.getScheme()) || localHttp)) {
            // 配置或地址未满足调用前提时抛出固定错误；详情由下一行说明。
            throw new IllegalStateException(
                    "Embedding provider requires HTTPS or loopback HTTP without URL credentials.");
        }
        // 兼容已带 /v1 与未带 /v1 的基础地址，统一生成向量接口端点。
        return URI.create(base.endsWith("/v1") ? base + "/embeddings" : base + "/v1/embeddings");
    }

    // 网络调用前限制批量规模，并禁止空文本。
    private void validateInput(List<String> texts) {
        // 输入列表不能为空、不能超批量上限，且每条文本都必须非空白。
        if (texts == null || texts.isEmpty() || texts.size() > properties.maxBatchSize()
                || texts.stream().anyMatch(text -> text == null || text.isBlank())) {
            // 向调用方指出批量输入契约无效，避免消耗供应商预算。
            throw new IllegalArgumentException("texts must contain 1 to maxBatchSize non-blank values.");
        }
    }

    // 根据已失败尝试次数计算退避；最多等待一秒。
    private void sleep(int attempt) {
        try {
            // 从 100 毫秒开始倍增等待，并限制最长等待时间。
            Thread.sleep(Math.min(1000L, 100L << attempt));
        // 线程中断表示调用应停止，不能当作普通网络错误继续重试。
        } catch (InterruptedException exception) {
            // 恢复中断标记，让上层线程调度仍可感知取消。
            Thread.currentThread().interrupt();
            // 退避被中断时终止重试，并保留该中断异常供线程取消诊断。
            throw new IllegalStateException("Embedding retry was interrupted.", exception);
        }
    }

    // 私有异常仅用于适配器内部区分可重试故障，不作为公开领域结果。
    private static final class RetryableEmbeddingException extends RuntimeException {
        // 保存已脱敏错误说明，避免携带原始传输异常。
        private RetryableEmbeddingException(String message) { super(message); }
    }
}
