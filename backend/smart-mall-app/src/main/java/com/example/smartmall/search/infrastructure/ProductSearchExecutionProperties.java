package com.example.smartmall.search.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.search.execution")
public record ProductSearchExecutionProperties(Duration timeout, Integer workers, Integer queueCapacity) {
    public ProductSearchExecutionProperties {
        timeout = timeout == null ? Duration.ofSeconds(4) : timeout;
        workers = workers == null ? 8 : workers;
        queueCapacity = queueCapacity == null ? 32 : queueCapacity;
        if (timeout.compareTo(Duration.ofMillis(100)) < 0 || timeout.compareTo(Duration.ofSeconds(30)) > 0
                || workers < 2 || workers > 32 || queueCapacity < 0 || queueCapacity > 256) {
            throw new IllegalArgumentException("Invalid product search execution limits.");
        }
    }
}
