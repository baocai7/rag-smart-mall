package com.example.smartmall.bootstrap.model;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties(prefix = "smart-mall.model.daily-budget")
public record ModelCallBudgetProperties(@DefaultValue("200") int chatCalls,
        @DefaultValue("1000") int embeddingCalls) {
    @ConstructorBinding
    public ModelCallBudgetProperties {
        if (chatCalls < 0 || chatCalls > 1_000_000 || embeddingCalls < 0 || embeddingCalls > 1_000_000) {
            throw new IllegalArgumentException("Daily model call limits must be between 0 and 1000000.");
        }
    }

    public ModelCallBudgetProperties() { this(200, 1000); }
}
