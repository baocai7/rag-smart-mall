package com.example.smartmall.trade.application;

import com.example.smartmall.trade.domain.CartLine;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record CheckoutPreviewResult(
        boolean ready,
        String previewToken,
        Instant expiresAt,
        long addressId,
        BigDecimal goodsAmount,
        BigDecimal freightAmount,
        BigDecimal payAmount,
        List<CartLine> items,
        List<InvalidLine> invalidLines) {

    public CheckoutPreviewResult {
        items = List.copyOf(items);
        invalidLines = List.copyOf(invalidLines);
    }

    public record InvalidLine(long skuId, String code, String message) {
    }
}
