package com.example.smartmall.trade.domain;

import java.math.BigDecimal;
import java.util.Map;

public record CartLine(
        long productId,
        long skuId,
        String title,
        String skuCode,
        Map<String, String> specs,
        Long coverFileId,
        int quantity,
        boolean selected,
        BigDecimal currentPrice,
        long availableQuantity,
        CartItemValidity validity) {

    public CartLine {
        specs = specs == null ? Map.of() : Map.copyOf(specs);
    }

    public boolean valid() {
        return validity == CartItemValidity.VALID;
    }
}
