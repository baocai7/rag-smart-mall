package com.example.smartmall.trade.api;

import com.example.smartmall.trade.domain.OrderSummary;
import java.util.List;

public record OrderSummaryResponse(
        String id,
        String orderNo,
        String status,
        String createdAt,
        String updatedAt,
        String goodsAmount,
        String freightAmount,
        String payAmount,
        List<OrderResponse.Item> items) {

    static OrderSummaryResponse from(OrderSummary summary) {
        return new OrderSummaryResponse(
                Long.toUnsignedString(summary.id()),
                summary.orderNo(),
                summary.status(),
                summary.createdAt().toString(),
                summary.updatedAt().toString(),
                summary.goodsAmount().toPlainString(),
                summary.freightAmount().toPlainString(),
                summary.payAmount().toPlainString(),
                summary.items().stream().map(OrderResponse.Item::from).toList());
    }
}
