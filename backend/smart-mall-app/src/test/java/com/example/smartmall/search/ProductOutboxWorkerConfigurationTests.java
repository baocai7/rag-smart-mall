package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

import com.example.smartmall.search.application.*;
import com.example.smartmall.search.infrastructure.ProductOutboxWorkerConfiguration;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class ProductOutboxWorkerConfigurationTests {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(Properties.class, ProductOutboxWorkerConfiguration.class,
                    ProductOutboxJobExecutor.class, ProductOutboxJobScheduler.class)
            .withBean(Clock.class, Clock::systemUTC)
            .withBean(ProductOutboxLeaseService.class, () -> mock(ProductOutboxLeaseService.class))
            .withBean(ProductOutboxWorkerService.class, () -> mock(ProductOutboxWorkerService.class));

    @Test
    void defaultsDoNotStartOutboxConsumption() {
        context.run(app -> assertThat(app).hasNotFailed().doesNotHaveBean(ProductOutboxJobScheduler.class)
                .doesNotHaveBean(ProductOutboxJobExecutor.class).doesNotHaveBean("productOutboxHeartbeatScheduler"));
    }

    @Test
    void optInWiresDedicatedSchedulersAndBindsDefaultBounds() {
        context.withPropertyValues("smart-mall.search.product-worker.enabled=true").run(app -> {
            assertThat(app).hasNotFailed().hasSingleBean(ProductOutboxJobScheduler.class)
                    .hasSingleBean(ProductOutboxJobExecutor.class).hasBean("productOutboxHeartbeatScheduler")
                    .hasBean("productOutboxTaskScheduler").hasBean("taskScheduler");
            assertThat(app.getBean(ProductOutboxWorkerProperties.class).jobsPerPoll()).isEqualTo(1);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ProductOutboxWorkerProperties.class)
    static class Properties { }
}
