// 声明 com.example.smartmall.bootstrap 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap;

// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.*;
// 引入 OrderPaymentRetentionConfiguration，用于项目内模块类型。
import com.example.smartmall.bootstrap.config.OrderPaymentRetentionConfiguration;
// 引入 OrderPaymentRetention，用于项目内模块类型。
import com.example.smartmall.shared.model.OrderPaymentRetention;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 ApplicationContextRunner，用于Spring 框架组件与集成接口。
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

// 验证 OrderPaymentRetentionDefaults 的实现、边界和失败处理；下方用例给出具体场景。
class OrderPaymentRetentionDefaultsTests {
    // 初始化应用上下文（ApplicationContextRunner），保存当前对象需要的状态。
    final ApplicationContextRunner context = new ApplicationContextRunner()
            // 为当前上下文测试指定要装配的用户配置类。
            .withUserConfiguration(OrderPaymentRetentionConfiguration.class)
            // 为本次上下文测试指定配置覆盖值。
            .withPropertyValues("smart-mall.trade.order-timeout.pending-payment-timeout=30m",
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "smart-mall.trade.order-timeout.batch-size=100");
    // 标记一个由 JUnit 执行的测试场景。
    @Test void existingDeploymentPropertyKeepsThirtyMinuteDefault() {
        // 开始校验实际结果 c.getBean(OrderPaymentRetention.class)).isEqualTo(new OrderPaymentRetention(30)))，后续链式断言给出期望。
        context.run(c -> assertThat(c.getBean(OrderPaymentRetention.class)).isEqualTo(new OrderPaymentRetention(30)));
    }
    // 标记一个由 JUnit 执行的测试场景。
    @Test void fiveAndOneHundredTwentyMinutesAreSupported() {
        // 逐个处理 `new int[]{5, 120}` 中的 minutes。
        for (int minutes : new int[] {5,120}) context.withPropertyValues(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.trade.order-timeout.pending-payment-timeout="+minutes+"m")
                // 开始校验实际结果 c.getBean(OrderPaymentRetention.class)).isEqualTo(new OrderPaymentRetention(minutes)))，后续链式断言给出期望。
                .run(c -> assertThat(c.getBean(OrderPaymentRetention.class)).isEqualTo(new OrderPaymentRetention(minutes)));
    }
    // 标记一个由 JUnit 执行的测试场景。
    @Test void invalidOrFractionalMinuteDeploymentValuesPreventStartup() {
        // 逐个处理 `new String[]{"0s", "4m", "121m", "301s", "300001ms", "-1m", "bad"}` 中的 值。
        for (String value : new String[] {"0s","4m","121m","301s","300001ms","-1m","bad"}) {
            // 为本次上下文测试指定配置覆盖值。
            context.withPropertyValues("smart-mall.trade.order-timeout.pending-payment-timeout="+value)
                    // 开始校验实际结果 c).hasFailed())，后续链式断言给出期望。
                    .run(c -> assertThat(c).hasFailed());
        }
    }
}
