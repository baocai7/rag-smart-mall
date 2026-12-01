// 声明 com.example.smartmall.bootstrap 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap;

// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.*;
// 引入 AnswerCitationConfiguration，用于项目内模块类型。
import com.example.smartmall.bootstrap.config.AnswerCitationConfiguration;
// 引入 AnswerCitationLimit，用于项目内模块类型。
import com.example.smartmall.shared.model.AnswerCitationLimit;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 ApplicationContextRunner，用于Spring 框架组件与集成接口。
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

// 验证 AnswerCitationDefaults 的实现、边界和失败处理；下方用例给出具体场景。
class AnswerCitationDefaultsTests {
    // 初始化应用上下文（ApplicationContextRunner），保存当前对象需要的状态。
    final ApplicationContextRunner context=new ApplicationContextRunner().withUserConfiguration(AnswerCitationConfiguration.class);
    // 标记一个由 JUnit 执行的测试场景。
    @Test void deploymentDefaultIsFive(){context.run(c->assertThat(c.getBean(AnswerCitationLimit.class)).isEqualTo(new AnswerCitationLimit(5)));}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void configuredTenIsSupported(){context.withPropertyValues("smart-mall.rag.answer-citations.max-citations=10").run(c->assertThat(c.getBean(AnswerCitationLimit.class)).isEqualTo(new AnswerCitationLimit(10)));}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void invalidDeploymentLimitsPreventStartup(){for(String value:new String[]{"0","11","-1","1.5","bad"})context.withPropertyValues("smart-mall.rag.answer-citations.max-citations="+value).run(c->assertThat(c).hasFailed());}
}
