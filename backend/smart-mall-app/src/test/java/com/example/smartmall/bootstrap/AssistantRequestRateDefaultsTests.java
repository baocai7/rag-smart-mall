package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.bootstrap.config.AssistantRequestRateConfiguration;
import com.example.smartmall.shared.model.AssistantRequestRateLimits;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AssistantRequestRateDefaultsTests {
    final ApplicationContextRunner context=new ApplicationContextRunner().withUserConfiguration(AssistantRequestRateConfiguration.class);
    @Test void defaultBindingIsTwentyAndOneHundred(){context.run(c->assertThat(c.getBean(AssistantRequestRateLimits.class)).isEqualTo(new AssistantRequestRateLimits(20,100)));}
    @Test void deploymentOverridesAreTypedAndUsed(){context.withPropertyValues("smart-mall.rag.request-rate.guest-requests-per-hour=1000","smart-mall.rag.request-rate.user-requests-per-hour=2000").run(c->assertThat(c.getBean(AssistantRequestRateLimits.class)).isEqualTo(new AssistantRequestRateLimits(1000,2000)));}
    @Test void invalidDeploymentLimitsPreventStartup(){for(String guest:new String[]{"0","-1","10001","invalid"})context.withPropertyValues("smart-mall.rag.request-rate.guest-requests-per-hour="+guest).run(c->assertThat(c).hasFailed());}
    @Test void userMustExceedGuestAndStayWithinTheSupportedMaximum(){for(String user:new String[]{"0","20","19","100001"})context.withPropertyValues("smart-mall.rag.request-rate.user-requests-per-hour="+user).run(c->assertThat(c).hasFailed());}
    @Test void typedDocumentAcceptsOnlyTheSameRanges(){assertThat(new AssistantRequestRateLimits(10000,100000).userRequestsPerHour()).isEqualTo(100000);for(int[] n:new int[][]{{0,100},{1,1},{20,19},{10001,10002},{1,100001}})assertThatThrownBy(()->new AssistantRequestRateLimits(n[0],n[1])).isInstanceOf(IllegalArgumentException.class);}
}
