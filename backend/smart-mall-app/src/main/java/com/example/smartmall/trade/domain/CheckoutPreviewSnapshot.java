package com.example.smartmall.trade.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record CheckoutPreviewSnapshot(
        long userId,
        long addressId,
        Instant addressUpdatedAt,
        List<Item> items,
        BigDecimal goodsAmount,
        BigDecimal freightAmount,
        BigDecimal payAmount,
        Instant issuedAt,
        Instant expiresAt) {

    public CheckoutPreviewSnapshot {
        items = List.copyOf(items);
    }

    public record Item(
            long productId,
            long skuId,
            int quantity,
            BigDecimal unitPrice) {

        public static Item from(CartLine line) {
            return new Item(
                    line.productId(), line.skuId(), line.quantity(), line.currentPrice());
        }
    }
}
