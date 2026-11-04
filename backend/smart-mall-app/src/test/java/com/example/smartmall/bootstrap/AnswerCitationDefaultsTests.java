package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.bootstrap.config.AnswerCitationConfiguration;
import com.example.smartmall.shared.model.AnswerCitationLimit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AnswerCitationDefaultsTests {
    final ApplicationContextRunner context=new ApplicationContextRunner().withUserConfiguration(AnswerCitationConfiguration.class);
    @Test void deploymentDefaultIsFive(){context.run(c->assertThat(c.getBean(AnswerCitationLimit.class)).isEqualTo(new AnswerCitationLimit(5)));}
    @Test void configuredTenIsSupported(){context.withPropertyValues("smart-mall.rag.answer-citations.max-citations=10").run(c->assertThat(c.getBean(AnswerCitationLimit.class)).isEqualTo(new AnswerCitationLimit(10)));}
    @Test void invalidDeploymentLimitsPreventStartup(){for(String value:new String[]{"0","11","-1","1.5","bad"})context.withPropertyValues("smart-mall.rag.answer-citations.max-citations="+value).run(c->assertThat(c).hasFailed());}
}
