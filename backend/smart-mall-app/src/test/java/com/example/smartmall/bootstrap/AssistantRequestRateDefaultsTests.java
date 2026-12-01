// 声明 com.example.smartmall.bootstrap 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap;

// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.*;
// 引入 AssistantRequestRateConfiguration，用于项目内模块类型。
import com.example.smartmall.bootstrap.config.AssistantRequestRateConfiguration;
// 引入 AssistantRequestRateLimits，用于项目内模块类型。
import com.example.smartmall.shared.model.AssistantRequestRateLimits;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 ApplicationContextRunner，用于Spring 框架组件与集成接口。
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

// 验证 AssistantRequestRateDefaults 的实现、边界和失败处理；下方用例给出具体场景。
class AssistantRequestRateDefaultsTests {
    // 初始化应用上下文（ApplicationContextRunner），保存当前对象需要的状态。
    final ApplicationContextRunner context=new ApplicationContextRunner().withUserConfiguration(AssistantRequestRateConfiguration.class);
    // 标记一个由 JUnit 执行的测试场景。
    @Test void defaultBindingIsTwentyAndOneHundred(){context.run(c->assertThat(c.getBean(AssistantRequestRateLimits.class)).isEqualTo(new AssistantRequestRateLimits(20,100)));}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void deploymentOverridesAreTypedAndUsed(){context.withPropertyValues("smart-mall.rag.request-rate.guest-requests-per-hour=1000","smart-mall.rag.request-rate.user-requests-per-hour=2000").run(c->assertThat(c.getBean(AssistantRequestRateLimits.class)).isEqualTo(new AssistantRequestRateLimits(1000,2000)));}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void invalidDeploymentLimitsPreventStartup(){for(String guest:new String[]{"0","-1","10001","invalid"})context.withPropertyValues("smart-mall.rag.request-rate.guest-requests-per-hour="+guest).run(c->assertThat(c).hasFailed());}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void userMustExceedGuestAndStayWithinTheSupportedMaximum(){for(String user:new String[]{"0","20","19","100001"})context.withPropertyValues("smart-mall.rag.request-rate.user-requests-per-hour="+user).run(c->assertThat(c).hasFailed());}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void typedDocumentAcceptsOnlyTheSameRanges(){assertThat(new AssistantRequestRateLimits(10000,100000).userRequestsPerHour()).isEqualTo(100000);for(int[] n:new int[][]{{0,100},{1,1},{20,19},{10001,10002},{1,100001}})assertThatThrownBy(()->new AssistantRequestRateLimits(n[0],n[1])).isInstanceOf(IllegalArgumentException.class);}
}
