package com.example.smartmall.fulfillment.application;

public record AdjustInventoryCommand(
        String inventoryId,
        Integer deltaOnHand,
        Integer version,
        String reason,
        String idempotencyKey) {
}
