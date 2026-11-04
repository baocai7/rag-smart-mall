package com.example.smartmall.bootstrap.config;

import com.example.smartmall.rag.application.AnswerCitationDefaults;
import com.example.smartmall.shared.model.AnswerCitationLimit;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods=false)
@EnableConfigurationProperties(AnswerCitationDefaults.class)
public class AnswerCitationConfiguration {
    @Bean AnswerCitationLimit answerCitationDefault(AnswerCitationDefaults defaults){return defaults.limit();}
}
