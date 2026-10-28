package com.example.smartmall.search;
import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.search.application.ProductCleanupProperties;import com.example.smartmall.search.infrastructure.ProductCleanupWorkerConfiguration;
import org.junit.jupiter.api.Test;import org.springframework.boot.test.context.runner.ApplicationContextRunner;import java.time.Duration;
class ProductCleanupConfigurationTests{
 final ApplicationContextRunner context=new ApplicationContextRunner().withUserConfiguration(ProductCleanupWorkerConfiguration.class);
 @Test void executionDefaultsOffAndOptInWiresDedicatedSchedulers(){context.run(app->assertThat(app).hasNotFailed().doesNotHaveBean("productCleanupTaskScheduler"));context.withPropertyValues("smart-mall.search.product-cleanup.enabled=true").run(app->assertThat(app).hasNotFailed().hasBean("productCleanupTaskScheduler").hasBean("productCleanupHeartbeatScheduler").hasBean("taskScheduler"));}
 @Test void invalidHeartbeatOrRuntimeBoundsAreRejected(){assertThatThrownBy(()->new ProductCleanupProperties(true,1000,0,21000,Duration.ofSeconds(5))).isInstanceOf(IllegalArgumentException.class);assertThatThrownBy(()->new ProductCleanupProperties(true,1000,0,1000,Duration.ofSeconds(3))).isInstanceOf(IllegalArgumentException.class);}
}
