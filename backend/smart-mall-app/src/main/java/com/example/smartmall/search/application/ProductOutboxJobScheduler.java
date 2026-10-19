package com.example.smartmall.search.application;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "smart-mall.search.product-worker", name = "enabled", havingValue = "true")
public class ProductOutboxJobScheduler {
    private final ProductOutboxLeaseService leases;
    private final ProductOutboxJobExecutor executor;
    private final ProductOutboxWorkerProperties properties;

    public ProductOutboxJobScheduler(ProductOutboxLeaseService leases, ProductOutboxJobExecutor executor,
            ProductOutboxWorkerProperties properties) {
        this.leases = leases;
        this.executor = executor;
        this.properties = properties;
    }

    @Scheduled(scheduler = "productOutboxTaskScheduler",
            initialDelayString = "${smart-mall.search.product-worker.initial-delay-ms:10000}",
            fixedDelayString = "${smart-mall.search.product-worker.scan-interval-ms:5000}")
    public void poll() {
        for (int i = 0; i < properties.jobsPerPoll() && !Thread.currentThread().isInterrupted(); i++) {
            String owner = "product-" + UUID.randomUUID();
            var claims = leases.claim(owner, 1);
            if (claims.isEmpty()) return;
            executor.execute(claims.getFirst(), owner);
        }
    }
}
