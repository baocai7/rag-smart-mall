package com.example.smartmall.search.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/** Keep semantic calls disabled until the real provider and index dimension have been verified. */
@ConfigurationProperties(prefix = "smart-mall.search.public-api")
public record PublicProductSearchProperties(boolean hybridEnabled, int rateMaxRequests,
        Duration rateWindow) {
    @ConstructorBinding
    public PublicProductSearchProperties {
        if (rateMaxRequests < 1 || rateMaxRequests > 10000 || rateWindow == null
                || rateWindow.compareTo(Duration.ofSeconds(1)) < 0
                || rateWindow.compareTo(Duration.ofHours(1)) > 0) {
            throw new IllegalArgumentException("Public search rate limit must be positive.");
        }
    }

    public PublicProductSearchProperties(boolean hybridEnabled) {
        this(hybridEnabled, 60, Duration.ofMinutes(1));
    }
}
