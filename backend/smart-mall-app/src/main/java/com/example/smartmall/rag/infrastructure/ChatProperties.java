package com.example.smartmall.rag.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "smart-mall.chat")
public record ChatProperties(
        String baseUrl,
        String apiKey,
        String modelName,
        Duration requestTimeout,
        @DefaultValue("2") int maxRetries,
        @DefaultValue("1024") int maxTokens,
        double temperature) {

    @ConstructorBinding
    public ChatProperties {
        baseUrl = baseUrl == null ? "" : baseUrl.trim();
        apiKey = apiKey == null ? "" : apiKey.trim();
        modelName = modelName == null ? "" : modelName.trim();
        requestTimeout = requestTimeout == null ? Duration.ofSeconds(15) : requestTimeout;
        if (maxRetries < 0 || maxRetries > 3) {
            throw new IllegalArgumentException("maxRetries must be between 0 and 3");
        }
        if (maxTokens < 1 || maxTokens > 8_192) {
            throw new IllegalArgumentException("maxTokens must be between 1 and 8192");
        }
        if (!Double.isFinite(temperature) || temperature < 0 || temperature > 2) {
            throw new IllegalArgumentException("temperature must be between 0 and 2");
        }
        if (requestTimeout.isZero() || requestTimeout.isNegative()) {
            throw new IllegalArgumentException("requestTimeout must be positive");
        }
    }

    public ChatProperties() {
        this("", "", "", Duration.ofSeconds(15), 2, 1_024, 0);
    }

    public boolean configured() {
        return !baseUrl.isBlank() && !apiKey.isBlank() && !modelName.isBlank();
    }

    @Override
    public String toString() {
        return "ChatProperties[configured=" + configured() + ", modelName="
                + (modelName.isBlank() ? "<unset>" : "<configured>") + ", requestTimeout="
                + requestTimeout + ", maxRetries=" + maxRetries + ", maxTokens=" + maxTokens
                + ", temperature=" + temperature + ", apiKey=<redacted>]";
    }
}
