package com.example.smartmall.fulfillment.domain;

public record InventorySearchQuery(
        Long warehouseId,
        Long skuId,
        String keyword,
        int page,
        int size) {
}
