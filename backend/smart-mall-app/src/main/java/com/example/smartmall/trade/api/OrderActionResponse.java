package com.example.smartmall.trade.api;

import com.example.smartmall.trade.application.OrderActionResult;

public record OrderActionResponse(
        String orderId,
        String status,
        int version,
        String cancelReason,
        String completedAt) {

    static OrderActionResponse from(OrderActionResult result) {
        return new OrderActionResponse(
                Long.toUnsignedString(result.orderId()),
                result.status(),
                result.version(),
                result.cancelReason(),
                result.completedAt() == null ? null : result.completedAt().toString());
    }
}
