package com.example.smartmall.catalog.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.catalog.dictionary")
public record DictionaryCacheProperties(Duration cacheTtl) {

    public DictionaryCacheProperties {
        if (cacheTtl == null || cacheTtl.isZero() || cacheTtl.isNegative()) {
            throw new IllegalArgumentException("Dictionary cache TTL must be positive");
        }
    }
}
