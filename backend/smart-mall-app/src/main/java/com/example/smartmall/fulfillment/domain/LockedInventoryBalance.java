package com.example.smartmall.fulfillment.domain;

public record LockedInventoryBalance(
        long id,
        long warehouseId,
        long skuId,
        int onHandQuantity,
        int reservedQuantity,
        int version) {
}
