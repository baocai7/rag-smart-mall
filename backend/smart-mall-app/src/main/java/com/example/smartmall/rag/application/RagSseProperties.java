package com.example.smartmall.rag.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("smart-mall.rag.sse")
public record RagSseProperties(Duration replayTtl, int replayMaxEvents, Duration heartbeatInterval) {

    public RagSseProperties {
        replayTtl = replayTtl == null ? Duration.ofMinutes(5) : replayTtl;
        replayMaxEvents = replayMaxEvents < 1 ? 200 : replayMaxEvents;
        heartbeatInterval = heartbeatInterval == null ? Duration.ofSeconds(10) : heartbeatInterval;
        if (replayTtl.isZero() || replayTtl.isNegative() || replayTtl.compareTo(Duration.ofMinutes(5)) > 0
                || replayMaxEvents > 200 || heartbeatInterval.isZero() || heartbeatInterval.isNegative()
                || heartbeatInterval.compareTo(Duration.ofMinutes(1)) > 0) {
            throw new IllegalArgumentException("RAG SSE settings are outside the allowed range.");
        }
    }
}
