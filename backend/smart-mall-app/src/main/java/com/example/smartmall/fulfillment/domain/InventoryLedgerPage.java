package com.example.smartmall.fulfillment.domain;

import java.util.List;

public record InventoryLedgerPage(
        long inventoryId,
        List<InventoryLedgerEntry> items,
        long total,
        int page,
        int size) {

    public InventoryLedgerPage {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
