package com.example.smartmall.bootstrap.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.features")
public record FeatureProperties(
        boolean exchangeEnabled,
        boolean mcpEnabled,
        boolean p2Enabled) {
}
