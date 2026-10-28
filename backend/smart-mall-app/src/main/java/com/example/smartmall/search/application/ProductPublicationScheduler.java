package com.example.smartmall.search.application;

import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import java.util.UUID;
import org.slf4j.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
public class ProductPublicationScheduler {
    private static final Logger LOG=LoggerFactory.getLogger(ProductPublicationScheduler.class);
    private final ProductPublicationLeaseService leases;
    private final ProductPublicationExecutor executor;
    private final ProductSearchIndexProvisioner indexes;
    public ProductPublicationScheduler(ProductPublicationLeaseService leases,ProductPublicationExecutor executor,ProductSearchIndexProvisioner indexes){this.leases=leases;this.executor=executor;this.indexes=indexes;}
    @Scheduled(scheduler="productRebuildTaskScheduler",initialDelayString="${smart-mall.search.product-rebuild.initial-delay-ms:10000}",fixedDelayString="${smart-mall.search.product-rebuild.scan-interval-ms:5000}")
    public void poll(){try{leases.claim(indexes.configuredContract().indexPrefix(),"publication-"+UUID.randomUUID()).ifPresent(executor::execute);}catch(RuntimeException unavailable){LOG.warn("product_publication_poll_failed code=PUBLISH_DEPENDENCY_UNAVAILABLE");}}
}
