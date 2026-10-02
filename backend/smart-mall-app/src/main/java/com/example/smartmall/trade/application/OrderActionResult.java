package com.example.smartmall.trade.application;

import java.time.Instant;

public record OrderActionResult(
        long orderId,
        String status,
        int version,
        String cancelReason,
        Instant completedAt,
        boolean replayed) {
}
