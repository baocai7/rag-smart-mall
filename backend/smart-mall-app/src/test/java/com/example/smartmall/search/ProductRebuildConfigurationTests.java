package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.search.application.ProductRebuildProperties;
import com.example.smartmall.search.infrastructure.ProductRebuildWorkerConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
class ProductRebuildConfigurationTests {
    final ApplicationContextRunner runner=new ApplicationContextRunner().withUserConfiguration(ProductRebuildWorkerConfiguration.class);
    @Test void workerIsOffByDefaultAndPropertiesRemainAvailable(){runner.run(c->{assertThat(c).hasNotFailed().hasSingleBean(ProductRebuildProperties.class).doesNotHaveBean("productRebuildTaskScheduler");assertThat(c.getBean(ProductRebuildProperties.class).enabled()).isFalse();});}
    @Test void explicitOptInHasDedicatedSchedulersAndInvalidBatchFails(){runner.withPropertyValues("smart-mall.search.product-rebuild.enabled=true","smart-mall.search.product-rebuild.batch-size=2").run(c->{assertThat(c).hasNotFailed().hasBean("productRebuildTaskScheduler").hasBean("productRebuildHeartbeatScheduler").hasBean("taskScheduler");assertThat(c.getBean(ProductRebuildProperties.class).batchSize()).isEqualTo(2);});runner.withPropertyValues("smart-mall.search.product-rebuild.batch-size=0").run(c->assertThat(c).hasFailed());}
}
