package com.example.smartmall.bootstrap.model;

import com.example.smartmall.shared.model.ModelCallBudgetLimits;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods=false)
public class ModelBudgetSettingsConfiguration {
    @Bean
    ModelCallBudgetLimits deploymentModelCallBudgetLimits(ModelCallBudgetProperties properties) {
        return new ModelCallBudgetLimits(properties.chatCalls(),properties.embeddingCalls());
    }
}
