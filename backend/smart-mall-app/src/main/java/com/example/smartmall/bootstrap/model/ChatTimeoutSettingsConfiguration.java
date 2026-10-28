package com.example.smartmall.bootstrap.model;

import com.example.smartmall.rag.infrastructure.ChatProperties;
import com.example.smartmall.shared.model.ChatRequestTimeoutDefaults;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods=false)
public class ChatTimeoutSettingsConfiguration {
    @Bean
    ChatRequestTimeoutDefaults deploymentChatRequestTimeout(ChatProperties properties) {
        return new ChatRequestTimeoutDefaults(properties.requestTimeout());
    }
}
