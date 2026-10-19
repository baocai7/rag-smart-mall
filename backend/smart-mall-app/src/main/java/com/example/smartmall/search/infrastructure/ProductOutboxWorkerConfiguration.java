package com.example.smartmall.search.infrastructure;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
@ConditionalOnProperty(prefix = "smart-mall.search.product-worker", name = "enabled", havingValue = "true")
public class ProductOutboxWorkerConfiguration {
    @Bean(name = "productOutboxTaskScheduler")
    ThreadPoolTaskScheduler productOutboxTaskScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("product-outbox-");
        scheduler.setRemoveOnCancelPolicy(true);
        return scheduler;
    }

    @Bean(name = "taskScheduler")
    @ConditionalOnMissingBean(name = "taskScheduler")
    ThreadPoolTaskScheduler taskScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("scheduled-task-");
        return scheduler;
    }

    @Bean(name = "productOutboxHeartbeatScheduler", destroyMethod = "shutdownNow")
    ScheduledExecutorService productOutboxHeartbeatScheduler() {
        return Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform()
                .daemon().name("product-outbox-heartbeat-", 0).factory());
    }
}
