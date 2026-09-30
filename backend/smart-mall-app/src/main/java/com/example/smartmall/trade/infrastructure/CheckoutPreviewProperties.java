package com.example.smartmall.trade.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.trade.checkout-preview")
public record CheckoutPreviewProperties(Duration ttl) {

    public CheckoutPreviewProperties {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("Checkout preview TTL must be positive");
        }
        if (ttl.compareTo(Duration.ofMinutes(15)) > 0) {
            throw new IllegalArgumentException("Checkout preview TTL must not exceed 15 minutes");
        }
    }
}
