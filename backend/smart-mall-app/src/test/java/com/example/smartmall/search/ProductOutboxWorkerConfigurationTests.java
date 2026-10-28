package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import java.util.*;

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
                    .hasBean("productOutboxTaskScheduler").hasBean("taskScheduler").doesNotHaveBean("productSearchIndexInitializer");
            assertThat(app.getBean(ProductOutboxWorkerProperties.class).jobsPerPoll()).isEqualTo(1);
        });
    }

    @Test void explicitBootstrapInitializesOnlyAnUntrackedFreshNamespace(){
        var provisioner=mock(ProductSearchIndexProvisioner.class);var routes=mock(ProductIndexRoutingRepository.class);var history=mock(ProductRebuildRepository.class);
        when(provisioner.configuredContract()).thenReturn(new ProductSearchIndexContract("bootstrap-test",1,2));
        context.withPropertyValues("smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initialize-read-alias=true")
                .withBean(ProductSearchIndexProvisioner.class,()->provisioner).withBean(ProductIndexRoutingRepository.class,()->routes).withBean(ProductRebuildRepository.class,()->history)
                .run(app->{assertThat(app).hasNotFailed().hasBean("productSearchIndexInitializer");app.getBean("productSearchIndexInitializer",org.springframework.boot.ApplicationRunner.class).run(new org.springframework.boot.DefaultApplicationArguments());verify(provisioner).ensureReadAlias();});
    }
    @Test void persistedRouteCannotBeReinitializedFromStaticVersion(){
        var provisioner=mock(ProductSearchIndexProvisioner.class);var routes=mock(ProductIndexRoutingRepository.class);var history=mock(ProductRebuildRepository.class);
        when(provisioner.configuredContract()).thenReturn(new ProductSearchIndexContract("bootstrap-test",1,2));when(routes.find("bootstrap-test")).thenReturn(Optional.of(new ProductIndexRoute(6,2,null,null,8)));
        context.withPropertyValues("smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initialize-read-alias=true")
                .withBean(ProductSearchIndexProvisioner.class,()->provisioner).withBean(ProductIndexRoutingRepository.class,()->routes).withBean(ProductRebuildRepository.class,()->history)
                .run(app->{app.getBean("productSearchIndexInitializer",org.springframework.boot.ApplicationRunner.class).run(new org.springframework.boot.DefaultApplicationArguments());verify(provisioner,never()).ensureReadAlias();});
    }
    @Test void survivingHistoryAlsoPreventsBootstrapWhenRouteIsMissing(){
        var provisioner=mock(ProductSearchIndexProvisioner.class);var routes=mock(ProductIndexRoutingRepository.class);var history=mock(ProductRebuildRepository.class);
        when(provisioner.configuredContract()).thenReturn(new ProductSearchIndexContract("bootstrap-test",1,2));when(history.list("bootstrap-test",null,1)).thenReturn(List.of(ProductRebuildFixtures.job(0,0,0,10,3)));
        context.withPropertyValues("smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initialize-read-alias=true")
                .withBean(ProductSearchIndexProvisioner.class,()->provisioner).withBean(ProductIndexRoutingRepository.class,()->routes).withBean(ProductRebuildRepository.class,()->history)
                .run(app->{app.getBean("productSearchIndexInitializer",org.springframework.boot.ApplicationRunner.class).run(new org.springframework.boot.DefaultApplicationArguments());verify(provisioner,never()).ensureReadAlias();});
    }
    @Test void explicitBootstrapWithMissingPrerequisitesCannotBreakSchedulerStartup(){
        context.withPropertyValues("smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initialize-read-alias=true")
                .run(app->{assertThat(app).hasNotFailed();app.getBean("productSearchIndexInitializer",org.springframework.boot.ApplicationRunner.class).run(new org.springframework.boot.DefaultApplicationArguments());});
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ProductOutboxWorkerProperties.class)
    static class Properties { }
}
