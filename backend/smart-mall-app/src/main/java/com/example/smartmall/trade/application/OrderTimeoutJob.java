package com.example.smartmall.trade.application;

import com.example.smartmall.trade.domain.OrderLifecycleRepository;
import com.example.smartmall.trade.infrastructure.OrderTimeoutProperties;
import com.example.smartmall.shared.model.OrderPaymentRetentionProvider;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "smart-mall.trade.order-timeout",
        name = "enabled",
        havingValue = "true")
public class OrderTimeoutJob {

    private static final Logger log = LoggerFactory.getLogger(OrderTimeoutJob.class);

    private final Clock clock;
    private final OrderLifecycleRepository repository;
    private final OrderLifecycleService lifecycleService;
    private final OrderTimeoutProperties properties;
    private final OrderPaymentRetentionProvider retention;

    public OrderTimeoutJob(
            Clock clock,
            OrderLifecycleRepository repository,
            OrderLifecycleService lifecycleService,
            OrderTimeoutProperties properties,
            OrderPaymentRetentionProvider retention) {
        this.clock = clock;
        this.repository = repository;
        this.lifecycleService = lifecycleService;
        this.properties = properties;
        this.retention = retention;
    }

    @Scheduled(
            initialDelayString = "${smart-mall.trade.order-timeout.initial-delay-ms:60000}",
            fixedDelayString = "${smart-mall.trade.order-timeout.scan-interval-ms:60000}")
    public void cancelExpiredOrders() {
        // Capture once before selecting any orders; publication only affects the next scan.
        Instant cutoff = clock.instant().minus(retention.current().duration());
        int cancelled = 0;
        int failed = 0;
        for (Long orderId : repository.findExpiredPendingOrderIds(cutoff, properties.batchSize())) {
            try {
                if (lifecycleService.expirePending(orderId, cutoff)) {
                    cancelled++;
                }
            } catch (RuntimeException exception) {
                failed++;
                log.error("order_timeout_cancel_failed orderId={} exceptionType={}",
                        Long.toUnsignedString(orderId), exception.getClass().getSimpleName());
            }
        }
        if (cancelled > 0 || failed > 0) {
            log.info("order_timeout_scan_finished cancelled={} failed={} cutoff={}",
                    cancelled, failed, cutoff);
        }
    }
}
