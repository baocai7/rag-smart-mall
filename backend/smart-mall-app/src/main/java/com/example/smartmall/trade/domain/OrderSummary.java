package com.example.smartmall.trade.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderSummary(
        long id,
        String orderNo,
        String status,
        Instant createdAt,
        Instant updatedAt,
        BigDecimal goodsAmount,
        BigDecimal freightAmount,
        BigDecimal payAmount,
        List<PlacedOrder.Item> items) {

    public OrderSummary {
        items = List.copyOf(items);
    }
}
