package com.example.smartmall.bootstrap.model;

import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
import com.example.smartmall.shared.model.EmbeddingRequestTimeoutDefaults;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods=false)
public class EmbeddingTimeoutSettingsConfiguration {
    @Bean
    EmbeddingRequestTimeoutDefaults deploymentEmbeddingRequestTimeout(EmbeddingProperties properties) {
        return new EmbeddingRequestTimeoutDefaults(properties.requestTimeout());
    }
}
