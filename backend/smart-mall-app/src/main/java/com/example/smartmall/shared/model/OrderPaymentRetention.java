package com.example.smartmall.shared.model;

import java.time.Duration;

/** Current scan policy for all pending orders; not a per-order frozen payment deadline. */
public record OrderPaymentRetention(int orderRetentionMinutes) {
    public OrderPaymentRetention {
        if (orderRetentionMinutes < 5 || orderRetentionMinutes > 120) {
            throw new IllegalArgumentException("Order payment retention must be 5 to 120 whole minutes.");
        }
    }

    public static OrderPaymentRetention from(Duration duration) {
        if (duration == null || duration.getNano() != 0 || duration.getSeconds() % 60 != 0
                || duration.getSeconds() < 300 || duration.getSeconds() > 7200) {
            throw new IllegalArgumentException("Order payment retention must be 5 to 120 whole minutes.");
        }
        return new OrderPaymentRetention((int) duration.toMinutes());
    }

    public Duration duration() { return Duration.ofMinutes(orderRetentionMinutes); }
}
