package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.bootstrap.config.OrderPaymentRetentionConfiguration;
import com.example.smartmall.shared.model.OrderPaymentRetention;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class OrderPaymentRetentionDefaultsTests {
    final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(OrderPaymentRetentionConfiguration.class)
            .withPropertyValues("smart-mall.trade.order-timeout.pending-payment-timeout=30m",
                    "smart-mall.trade.order-timeout.batch-size=100");
    @Test void existingDeploymentPropertyKeepsThirtyMinuteDefault() {
        context.run(c -> assertThat(c.getBean(OrderPaymentRetention.class)).isEqualTo(new OrderPaymentRetention(30)));
    }
    @Test void fiveAndOneHundredTwentyMinutesAreSupported() {
        for (int minutes : new int[] {5,120}) context.withPropertyValues(
                "smart-mall.trade.order-timeout.pending-payment-timeout="+minutes+"m")
                .run(c -> assertThat(c.getBean(OrderPaymentRetention.class)).isEqualTo(new OrderPaymentRetention(minutes)));
    }
    @Test void invalidOrFractionalMinuteDeploymentValuesPreventStartup() {
        for (String value : new String[] {"0s","4m","121m","301s","300001ms","-1m","bad"}) {
            context.withPropertyValues("smart-mall.trade.order-timeout.pending-payment-timeout="+value)
                    .run(c -> assertThat(c).hasFailed());
        }
    }
}
