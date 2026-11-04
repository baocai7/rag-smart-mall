package com.example.smartmall.rag.application;

import com.example.smartmall.shared.model.AnswerCitationLimit;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("smart-mall.rag.answer-citations")
public record AnswerCitationDefaults(@DefaultValue("5") int maxCitations) {
    public AnswerCitationDefaults {new AnswerCitationLimit(maxCitations);}
    public AnswerCitationLimit limit(){return new AnswerCitationLimit(maxCitations);}
}
