package com.example.smartmall.search.application;
import java.util.UUID;
import org.slf4j.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
@Component
@ConditionalOnProperty(prefix="smart-mall.search.product-cleanup",name="enabled",havingValue="true")
public class ProductCleanupScheduler {
    private static final Logger LOG=LoggerFactory.getLogger(ProductCleanupScheduler.class);
    private final ProductCleanupTaskService tasks;private final ProductCleanupExecutor executor;
    public ProductCleanupScheduler(ProductCleanupTaskService tasks,ProductCleanupExecutor executor){this.tasks=tasks;this.executor=executor;}
    @Scheduled(scheduler="productCleanupTaskScheduler",initialDelayString="${smart-mall.search.product-cleanup.initial-delay-ms:10000}",fixedDelayString="${smart-mall.search.product-cleanup.scan-interval-ms:5000}")
    public void poll(){try{tasks.claim("cleanup-"+UUID.randomUUID()).ifPresent(executor::execute);}catch(RuntimeException e){LOG.warn("product_cleanup_poll_unavailable");}}
}
