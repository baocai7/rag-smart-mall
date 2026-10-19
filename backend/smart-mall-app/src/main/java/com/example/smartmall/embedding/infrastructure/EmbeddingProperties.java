package com.example.smartmall.embedding.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "smart-mall.embedding")
public record EmbeddingProperties(
        String baseUrl,
        String apiKey,
        String modelName,
        Integer dimensions,
        Duration requestTimeout,
        @DefaultValue("10") int maxBatchSize,
        @DefaultValue("2") int maxRetries) {

    @ConstructorBinding
    public EmbeddingProperties {
        baseUrl = baseUrl == null ? "" : baseUrl.trim();
        apiKey = apiKey == null ? "" : apiKey.trim();
        modelName = modelName == null || modelName.isBlank()
                ? "text-embedding-v4" : modelName.trim();
        requestTimeout = requestTimeout == null ? Duration.ofSeconds(5) : requestTimeout;
        if (maxBatchSize < 1 || maxBatchSize > 256) {
            throw new IllegalArgumentException("maxBatchSize must be between 1 and 256");
        }
        // Documented provider limits also apply when an older local configuration says 32.
        int modelLimit = switch (modelName) {
            case "text-embedding-v3", "text-embedding-v4" -> 10;
            case "text-embedding-v1", "text-embedding-v2" -> 25;
            case "qwen3.7-text-embedding", "qwen3.7-text-embedding-flash" -> 20;
            default -> 256;
        };
        maxBatchSize = Math.min(maxBatchSize, modelLimit);
        if (maxRetries < 0 || maxRetries > 3) {
            throw new IllegalArgumentException("maxRetries must be between 0 and 3");
        }
        if (requestTimeout.isZero() || requestTimeout.isNegative()) {
            throw new IllegalArgumentException("requestTimeout must be positive");
        }
        if (dimensions != null && dimensions < 1) {
            throw new IllegalArgumentException("dimensions must be positive when supplied");
        }
    }

    public EmbeddingProperties() {
        this("", "", "text-embedding-v4", null, Duration.ofSeconds(5), 10, 2);
    }

    public boolean configured() {
        return !baseUrl.isBlank() && !apiKey.isBlank() && dimensions != null;
    }

    @Override
    public String toString() {
        return "EmbeddingProperties[configured=" + configured() + ", dimensions=" + dimensions
                + ", requestTimeout=" + requestTimeout + ", maxBatchSize=" + maxBatchSize
                + ", maxRetries=" + maxRetries + ", apiKey=<redacted>]";
    }
}
