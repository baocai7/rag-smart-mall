package com.example.smartmall.trade.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.trade.order-timeout")
public record OrderTimeoutProperties(
        boolean enabled,
        Duration pendingPaymentTimeout,
        int batchSize) {

    public OrderTimeoutProperties {
        if (pendingPaymentTimeout == null || pendingPaymentTimeout.isZero()
                || pendingPaymentTimeout.isNegative()) {
            throw new IllegalArgumentException("Pending-payment timeout must be positive");
        }
        if (batchSize < 1 || batchSize > 1000) {
            throw new IllegalArgumentException("Order timeout batch size must be between 1 and 1000");
        }
    }
}
