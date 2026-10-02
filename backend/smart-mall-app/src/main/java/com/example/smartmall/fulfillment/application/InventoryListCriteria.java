package com.example.smartmall.fulfillment.application;

public record InventoryListCriteria(
        String warehouseId,
        String skuId,
        String q,
        String page,
        String size) {
}
