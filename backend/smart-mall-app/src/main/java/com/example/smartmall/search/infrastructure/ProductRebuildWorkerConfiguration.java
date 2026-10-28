package com.example.smartmall.search.infrastructure;

import com.example.smartmall.search.application.ProductRebuildProperties;
import java.util.concurrent.*;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration(proxyBeanMethods=false)
@EnableConfigurationProperties(ProductRebuildProperties.class)
public class ProductRebuildWorkerConfiguration {
    @Bean(name="productRebuildTaskScheduler")
    @ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
    ThreadPoolTaskScheduler productRebuildTaskScheduler(){var scheduler=new ThreadPoolTaskScheduler();scheduler.setPoolSize(1);scheduler.setThreadNamePrefix("product-rebuild-");scheduler.setRemoveOnCancelPolicy(true);return scheduler;}
    @Bean(name="productRebuildHeartbeatScheduler",destroyMethod="shutdownNow")
    @ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
    ScheduledExecutorService productRebuildHeartbeatScheduler(){return Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("product-rebuild-heartbeat-",0).factory());}
    @Bean(name="taskScheduler")
    @ConditionalOnMissingBean(name="taskScheduler")
    @ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
    ThreadPoolTaskScheduler taskScheduler(){var scheduler=new ThreadPoolTaskScheduler();scheduler.setPoolSize(2);scheduler.setThreadNamePrefix("scheduled-task-");return scheduler;}

}
