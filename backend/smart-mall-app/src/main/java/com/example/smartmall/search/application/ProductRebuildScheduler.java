package com.example.smartmall.search.application;

import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
public class ProductRebuildScheduler {
    private final ProductRebuildLeaseService leases;private final ProductRebuildExecutor executor;private final ProductSearchIndexProvisioner indexes;
    public ProductRebuildScheduler(ProductRebuildLeaseService leases,ProductRebuildExecutor executor,ProductSearchIndexProvisioner indexes){this.leases=leases;this.executor=executor;this.indexes=indexes;}
    @Scheduled(scheduler="productRebuildTaskScheduler",initialDelayString="${smart-mall.search.product-rebuild.initial-delay-ms:10000}",fixedDelayString="${smart-mall.search.product-rebuild.scan-interval-ms:5000}")
    public void poll(){leases.claim(indexes.configuredContract().indexPrefix(),"rebuild-"+UUID.randomUUID()).ifPresent(executor::execute);}
}
