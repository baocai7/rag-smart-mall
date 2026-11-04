package com.example.smartmall.bootstrap.config;

import com.example.smartmall.rag.application.KnowledgeRetrievalDefaults;
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods=false)
@EnableConfigurationProperties(KnowledgeRetrievalDefaults.class)
public class KnowledgeRetrievalConfiguration {
    @Bean KnowledgeRetrievalSettings knowledgeRetrievalDefault(KnowledgeRetrievalDefaults defaults) { return defaults.settings(); }
}
