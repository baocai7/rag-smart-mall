package com.example.smartmall.bootstrap.config;

import com.example.smartmall.rag.application.AssistantRequestRateDefaults;
import com.example.smartmall.shared.model.AssistantRequestRateLimits;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AssistantRequestRateDefaults.class)
public class AssistantRequestRateConfiguration {
    @Bean AssistantRequestRateLimits assistantRequestRateDefaults(AssistantRequestRateDefaults defaults) { return defaults.limits(); }
}
