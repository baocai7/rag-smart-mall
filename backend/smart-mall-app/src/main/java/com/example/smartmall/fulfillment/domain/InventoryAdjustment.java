package com.example.smartmall.fulfillment.domain;

import java.time.LocalDateTime;
import java.util.Arrays;

public record InventoryAdjustment(
        long ledgerId,
        long inventoryId,
        long warehouseId,
        long skuId,
        String idempotencyKey,
        byte[] requestHash,
        int deltaOnHand,
        int beforeOnHand,
        int afterOnHand,
        int reservedQuantity,
        int beforeVersion,
        int afterVersion,
        String reason,
        long actorUserId,
        String traceId,
        LocalDateTime createdAt) {

    public InventoryAdjustment {
        requestHash = requestHash.clone();
    }

    @Override
    public byte[] requestHash() {
        return requestHash.clone();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof InventoryAdjustment that)) {
            return false;
        }
        return ledgerId == that.ledgerId
                && inventoryId == that.inventoryId
                && actorUserId == that.actorUserId
                && Arrays.equals(requestHash, that.requestHash);
    }

    @Override
    public int hashCode() {
        int result = Long.hashCode(ledgerId);
        result = 31 * result + Long.hashCode(inventoryId);
        result = 31 * result + Long.hashCode(actorUserId);
        return 31 * result + Arrays.hashCode(requestHash);
    }
}
