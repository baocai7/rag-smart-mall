package com.example.smartmall.rag.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("smart-mall.rag.recovery")
public record RagStreamRecoveryProperties(@DefaultValue("true") boolean enabled,
        @DefaultValue("100") int batchSize, @DefaultValue("30000") long scanIntervalMs,
        @DefaultValue("30000") long initialDelayMs, @DefaultValue("30s") Duration gracePeriod) {

    @ConstructorBinding
    public RagStreamRecoveryProperties {
        gracePeriod = gracePeriod == null ? Duration.ofSeconds(30) : gracePeriod;
        if (batchSize < 1 || batchSize > 500 || scanIntervalMs < 1_000 || scanIntervalMs > 300_000
                || initialDelayMs < 0 || gracePeriod.compareTo(Duration.ofSeconds(1)) < 0
                || gracePeriod.compareTo(Duration.ofMinutes(5)) > 0) {
            throw new IllegalArgumentException("RAG stream recovery settings are outside supported bounds.");
        }
    }

    public RagStreamRecoveryProperties() {
        this(true, 100, 30_000, 30_000, Duration.ofSeconds(30));
    }
}
