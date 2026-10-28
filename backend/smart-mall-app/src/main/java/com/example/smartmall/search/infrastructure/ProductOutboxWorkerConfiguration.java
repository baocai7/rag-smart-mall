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

    /** Optional single-deployment bootstrap; never use static configuration to recover persisted generations. */
    @Bean
    @ConditionalOnProperty(prefix="smart-mall.search.product-worker",name="initialize-read-alias",havingValue="true")
    org.springframework.boot.ApplicationRunner productSearchIndexInitializer(
            org.springframework.beans.factory.ObjectProvider<ProductSearchIndexProvisioner> provisioners,
            org.springframework.beans.factory.ObjectProvider<com.example.smartmall.search.domain.ProductIndexRoutingRepository> routes,
            org.springframework.beans.factory.ObjectProvider<com.example.smartmall.search.domain.ProductRebuildRepository> rebuilds) {
        return args -> {
            var provisioner=provisioners.getIfAvailable();var route=routes.getIfAvailable();var history=rebuilds.getIfAvailable();
            if(provisioner==null||route==null||history==null)return;
            try {
                String namespace=provisioner.configuredContract().indexPrefix();
                if(route.find(namespace).isPresent()||!history.list(namespace,null,1).isEmpty())return;
                provisioner.ensureReadAlias();
            } catch (RuntimeException e) {
                // Upstream bodies and SQL details must not be emitted by bootstrap diagnostics.
                org.slf4j.LoggerFactory.getLogger(ProductOutboxWorkerConfiguration.class)
                        .warn("product_index_bootstrap_unavailable; verify deployment prerequisites");
            }
        };
    }
}
