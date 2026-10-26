package com.example.smartmall.rag.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("smart-mall.rag.guide")
public record GuideStateProperties(Duration stateTtl, Integer maxRounds) {
    public GuideStateProperties {
        stateTtl=stateTtl==null?Duration.ofMinutes(30):stateTtl;
        maxRounds=maxRounds==null?5:maxRounds;
        if (stateTtl.compareTo(Duration.ofSeconds(10))<0 || stateTtl.compareTo(Duration.ofHours(1))>0
                || maxRounds<1 || maxRounds>5) throw new IllegalArgumentException("Invalid guide state limits.");
    }
}
