package com.example.smartmall.fulfillment.application;

import com.example.smartmall.fulfillment.domain.InventoryAdjustment;

public record InventoryAdjustmentResult(
        InventoryAdjustment adjustment,
        boolean replayed) {
}
