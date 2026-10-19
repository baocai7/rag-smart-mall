package com.example.smartmall.search.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties(prefix = "smart-mall.search.product-worker")
public record ProductOutboxWorkerProperties(@DefaultValue("false") boolean enabled,
        @DefaultValue("1") int jobsPerPoll, @DefaultValue("5000") long scanIntervalMs,
        @DefaultValue("10000") long initialDelayMs, @DefaultValue("20000") long heartbeatIntervalMs,
        @DefaultValue("5m") Duration maxRunTime) {
    @ConstructorBinding
    public ProductOutboxWorkerProperties {
        maxRunTime = maxRunTime == null ? Duration.ofMinutes(5) : maxRunTime;
        if (jobsPerPoll < 1 || jobsPerPoll > 10 || scanIntervalMs < 1000 || initialDelayMs < 0
                || heartbeatIntervalMs < 1000 || heartbeatIntervalMs > 20_000
                || maxRunTime.compareTo(Duration.ofSeconds(5)) < 0
                || maxRunTime.compareTo(Duration.ofMinutes(30)) > 0) {
            throw new IllegalArgumentException("Product outbox worker settings are outside supported bounds.");
        }
    }
    public ProductOutboxWorkerProperties() { this(false, 1, 5000, 10000, 20000, Duration.ofMinutes(5)); }
}
