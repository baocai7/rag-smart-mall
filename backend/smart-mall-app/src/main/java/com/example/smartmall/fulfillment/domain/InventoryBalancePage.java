package com.example.smartmall.fulfillment.domain;

import java.util.List;

public record InventoryBalancePage(
        List<InventoryBalance> items,
        long total,
        int page,
        int size) {

    public InventoryBalancePage {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
