package com.example.smartmall.trade.domain;

import java.math.BigDecimal;

public record CartSkuAvailability(
        long skuId,
        BigDecimal currentPrice,
        long availableQuantity,
        boolean productSellable,
        boolean skuEnabled) {

    public boolean sellable() {
        return productSellable && skuEnabled;
    }
}
