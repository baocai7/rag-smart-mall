package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.domain.InventoryLedgerEntry;
import com.example.smartmall.fulfillment.domain.InventoryLedgerPage;
import java.util.List;

public record InventoryLedgerPageResponse(
        String inventoryId,
        List<Item> items,
        long total,
        int page,
        int size) {

    static InventoryLedgerPageResponse from(InventoryLedgerPage page) {
        return new InventoryLedgerPageResponse(
                Long.toUnsignedString(page.inventoryId()),
                page.items().stream().map(Item::from).toList(),
                page.total(),
                page.page(),
                page.size());
    }

    public record Item(
            String id,
            String orderId,
            String businessType,
            int deltaOnHand,
            int deltaReserved,
            int beforeOnHand,
            int afterOnHand,
            int beforeReserved,
            int afterReserved,
            String reason,
            String actorUserId,
            String traceId,
            String createdAt) {

        private static Item from(InventoryLedgerEntry entry) {
            return new Item(
                    Long.toUnsignedString(entry.id()),
                    unsigned(entry.orderId()),
                    entry.businessType(),
                    entry.deltaOnHand(),
                    entry.deltaReserved(),
                    entry.beforeOnHand(),
                    entry.afterOnHand(),
                    entry.beforeReserved(),
                    entry.afterReserved(),
                    entry.reason(),
                    unsigned(entry.actorUserId()),
                    entry.traceId(),
                    entry.createdAt().toString());
        }

        private static String unsigned(Long value) {
            return value == null ? null : Long.toUnsignedString(value);
        }
    }
}
