package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.domain.InventoryAdjustment;

public record InventoryAdjustmentResponse(
        String ledgerId,
        String inventoryId,
        int deltaOnHand,
        int beforeOnHand,
        int afterOnHand,
        int reservedQuantity,
        int version,
        String reason,
        String actorUserId,
        String traceId,
        String createdAt) {

    static InventoryAdjustmentResponse from(InventoryAdjustment adjustment) {
        return new InventoryAdjustmentResponse(
                Long.toUnsignedString(adjustment.ledgerId()),
                Long.toUnsignedString(adjustment.inventoryId()),
                adjustment.deltaOnHand(),
                adjustment.beforeOnHand(),
                adjustment.afterOnHand(),
                adjustment.reservedQuantity(),
                adjustment.afterVersion(),
                adjustment.reason(),
                Long.toUnsignedString(adjustment.actorUserId()),
                adjustment.traceId(),
                adjustment.createdAt().toString());
    }
}
