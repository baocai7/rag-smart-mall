package com.example.smartmall.fulfillment.domain;

import java.time.LocalDateTime;

public record InventoryLedgerEntry(
        long id,
        Long orderId,
        String businessType,
        int deltaOnHand,
        int deltaReserved,
        int beforeOnHand,
        int afterOnHand,
        int beforeReserved,
        int afterReserved,
        String reason,
        Long actorUserId,
        String traceId,
        LocalDateTime createdAt) {
}
