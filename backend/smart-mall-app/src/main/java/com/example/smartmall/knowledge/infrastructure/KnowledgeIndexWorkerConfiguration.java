package com.example.smartmall.knowledge.infrastructure;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
@ConditionalOnProperty(prefix = "smart-mall.knowledge.index-worker", name = "enabled", havingValue = "true")
public class KnowledgeIndexWorkerConfiguration {
    @Bean(name = "knowledgeIndexTaskScheduler")
    ThreadPoolTaskScheduler knowledgeIndexTaskScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("knowledge-index-");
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

    @Bean(name = "knowledgeIndexHeartbeatScheduler", destroyMethod = "shutdownNow")
    ScheduledExecutorService knowledgeIndexHeartbeatScheduler() {
        return Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform()
                .daemon().name("knowledge-index-heartbeat-", 0).factory());
    }
}
