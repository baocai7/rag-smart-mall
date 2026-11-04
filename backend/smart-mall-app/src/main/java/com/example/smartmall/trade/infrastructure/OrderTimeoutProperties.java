package com.example.smartmall.trade.infrastructure;

import java.time.Duration;
import com.example.smartmall.shared.model.OrderPaymentRetention;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.trade.order-timeout")
public record OrderTimeoutProperties(
        boolean enabled,
        Duration pendingPaymentTimeout,
        int batchSize) {

    public OrderTimeoutProperties {
        OrderPaymentRetention.from(pendingPaymentTimeout);
        if (batchSize < 1 || batchSize > 1000) {
            throw new IllegalArgumentException("Order timeout batch size must be between 1 and 1000");
        }
    }
}
