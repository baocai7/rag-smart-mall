package com.example.smartmall.fulfillment.domain;

import java.time.LocalDateTime;

public record InventoryBalance(
        long id,
        long warehouseId,
        String warehouseCode,
        String warehouseName,
        String warehouseStatus,
        long skuId,
        String skuCode,
        String skuStatus,
        long productId,
        String productNo,
        String productTitle,
        int onHandQuantity,
        int reservedQuantity,
        int availableQuantity,
        int version,
        LocalDateTime updatedAt) {
}
