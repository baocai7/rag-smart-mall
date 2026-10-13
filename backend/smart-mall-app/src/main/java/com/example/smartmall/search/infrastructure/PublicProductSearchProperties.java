package com.example.smartmall.search.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Keep semantic calls disabled until the real provider and index dimension have been verified. */
@ConfigurationProperties(prefix = "smart-mall.search.public-api")
public record PublicProductSearchProperties(boolean hybridEnabled) { }
