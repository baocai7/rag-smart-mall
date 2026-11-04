package com.example.smartmall.rag.application;

import com.example.smartmall.shared.model.AssistantRequestRateLimits;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("smart-mall.rag.request-rate")
public record AssistantRequestRateDefaults(@DefaultValue("20") int guestRequestsPerHour,
        @DefaultValue("100") int userRequestsPerHour) {
    public AssistantRequestRateDefaults { new AssistantRequestRateLimits(guestRequestsPerHour, userRequestsPerHour); }
    public AssistantRequestRateLimits limits() { return new AssistantRequestRateLimits(guestRequestsPerHour, userRequestsPerHour); }
}
