package com.example.smartmall.rag.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("smart-mall.rag.stream")
public record RagStreamExecutionProperties(Duration timeout, int poolSize, int queueCapacity) {
    public RagStreamExecutionProperties {
        timeout = timeout == null ? Duration.ofSeconds(30) : timeout;
        poolSize = poolSize < 1 ? 2 : poolSize;
        queueCapacity = queueCapacity < 1 ? 32 : queueCapacity;
        if (timeout.isNegative() || timeout.isZero() || timeout.compareTo(Duration.ofMinutes(5)) > 0
                || poolSize > 16 || queueCapacity > 1_000) {
            throw new IllegalArgumentException("RAG stream execution settings are outside the allowed range.");
        }
    }
}
