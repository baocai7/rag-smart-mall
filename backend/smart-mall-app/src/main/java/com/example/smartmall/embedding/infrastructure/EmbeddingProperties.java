package com.example.smartmall.embedding.infrastructure;

// 引入 Duration，提供时间、集合、数值或传输等基础类型。
import java.time.Duration;
// 引入 ConfigurationProperties，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 引入 ConstructorBinding，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.boot.context.properties.bind.ConstructorBinding;
// 引入 DefaultValue，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.boot.context.properties.bind.DefaultValue;

// 把指定前缀下的应用配置绑定到这个不可变配置对象。
@ConfigurationProperties(prefix = "smart-mall.embedding")
// 绑定向量服务配置，并校验批量、重试、超时与维数边界。
public record EmbeddingProperties(
        // 向量供应商基础地址，发送请求前还需安全校验。
        String baseUrl,
        // 仅用于供应商认证的配置值，不应进入日志或公开契约。
        String apiKey,
        // 供应商模型名称。
        String modelName,
        // 预期向量维数，用于与索引契约核对。
        Integer dimensions,
        // 每次供应商请求的超时时长。
        Duration requestTimeout,
        // 单次向量化允许的最大文本条数。
        @DefaultValue("10") int maxBatchSize,
        // 首次调用之外允许的额外重试次数。
        @DefaultValue("2") int maxRetries) {

    // 通过构造器完成配置绑定，并执行紧凑构造器的校验。
    @ConstructorBinding
    // 统一默认值并收紧供应商约束，避免旧配置造成超量请求。
    public EmbeddingProperties {
        // 未配置地址转为空串；去掉两端空白供后续端点校验。
        baseUrl = baseUrl == null ? "" : baseUrl.trim();
        // 未配置密钥转为空串，仅保存在配置对象内用于请求认证。
        apiKey = apiKey == null ? "" : apiKey.trim();
        // 未填写模型时采用 text-embedding-v4，否则去除两端空白。
        modelName = modelName == null || modelName.isBlank()
                ? "text-embedding-v4" : modelName.trim();
        // 未指定超时则每次请求使用五秒上限。
        requestTimeout = requestTimeout == null ? Duration.ofSeconds(5) : requestTimeout;
        // 先限制批量配置在一至 256 之间，再应用模型自身上限。
        if (maxBatchSize < 1 || maxBatchSize > 256) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("maxBatchSize must be between 1 and 256");
        }
        // Documented provider limits also apply when an older local configuration says 32.
        // 根据模型名称选择供应商支持的最大输入条数。
        int modelLimit = switch (modelName) {
            // v3 与 v4 单次最多十条，旧版 32 条配置也会被压缩。
            case "text-embedding-v3", "text-embedding-v4" -> 10;
            // v1 与 v2 单批最多 25 条。
            case "text-embedding-v1", "text-embedding-v2" -> 25;
            // qwen3.7 系列单批最多 20 条。
            case "qwen3.7-text-embedding", "qwen3.7-text-embedding-flash" -> 20;
            // 未列出的模型采用通用上限 256。
            default -> 256;
        };
        // 取用户配置与模型上限的较小值，避免突破任一约束。
        maxBatchSize = Math.min(maxBatchSize, modelLimit);
        // 最多允许额外重试三次，负数不合法。
        if (maxRetries < 0 || maxRetries > 3) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("maxRetries must be between 0 and 3");
        }
        // 超时必须是正时长，否则 HTTP 请求无法合理受限。
        if (requestTimeout.isZero() || requestTimeout.isNegative()) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("requestTimeout must be positive");
        }
        // 允许尚未配置维数；一旦填写就必须为正。
        if (dimensions != null && dimensions < 1) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("dimensions must be positive when supplied");
        }
    }

    // 提供未配置供应商时的默认配置，保留空地址和空密钥。
    public EmbeddingProperties() {
        // 默认五秒超时、十条批量和两次额外重试，维数待显式配置。
        this("", "", "text-embedding-v4", null, Duration.ofSeconds(5), 10, 2);
    }

    // 判断是否同时具备地址、密钥和维数，供请求前快速失败。
    public boolean configured() {
        // 三项必要配置同时存在才允许调用向量服务。
        return !baseUrl.isBlank() && !apiKey.isBlank() && dimensions != null;
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 日志展示时只输出运行边界，隐藏地址和真实密钥。
    public String toString() {
        // 输出配置是否齐全、维数和超时等非敏感诊断字段。
        return "EmbeddingProperties[configured=" + configured() + ", dimensions=" + dimensions
                + ", requestTimeout=" + requestTimeout + ", maxBatchSize=" + maxBatchSize
                + ", maxRetries=" + maxRetries + ", apiKey=<redacted>]";
    }
}
