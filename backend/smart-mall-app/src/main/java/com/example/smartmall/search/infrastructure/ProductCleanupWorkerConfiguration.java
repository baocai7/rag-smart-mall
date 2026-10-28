package com.example.smartmall.search.infrastructure;
import com.example.smartmall.search.application.ProductCleanupProperties;
import java.util.concurrent.*;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
@Configuration(proxyBeanMethods=false)
@EnableConfigurationProperties(ProductCleanupProperties.class)
public class ProductCleanupWorkerConfiguration {
    @Bean(name="productCleanupTaskScheduler")
    @ConditionalOnProperty(prefix="smart-mall.search.product-cleanup",name="enabled",havingValue="true")
    ThreadPoolTaskScheduler scheduler(){var s=new ThreadPoolTaskScheduler();s.setPoolSize(1);s.setThreadNamePrefix("product-cleanup-");s.setRemoveOnCancelPolicy(true);return s;}
    @Bean(name="productCleanupHeartbeatScheduler",destroyMethod="shutdownNow")
    @ConditionalOnProperty(prefix="smart-mall.search.product-cleanup",name="enabled",havingValue="true")
    ScheduledExecutorService heartbeat(){return Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("product-cleanup-heartbeat-",0).factory());}
    @Bean(name="taskScheduler")
    @ConditionalOnMissingBean(name="taskScheduler")
    @ConditionalOnProperty(prefix="smart-mall.search.product-cleanup",name="enabled",havingValue="true")
    ThreadPoolTaskScheduler fallback(){var s=new ThreadPoolTaskScheduler();s.setPoolSize(2);s.setThreadNamePrefix("scheduled-task-");return s;}
}
