package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.domain.InventoryBalance;
import com.example.smartmall.fulfillment.domain.InventoryBalancePage;
import java.util.List;

public record InventoryPageResponse(
        List<Item> items,
        long total,
        int page,
        int size) {

    static InventoryPageResponse from(InventoryBalancePage page) {
        return new InventoryPageResponse(
                page.items().stream().map(Item::from).toList(),
                page.total(),
                page.page(),
                page.size());
    }

    public record Item(
            String id,
            Warehouse warehouse,
            Sku sku,
            int onHandQuantity,
            int reservedQuantity,
            int availableQuantity,
            int version,
            String updatedAt) {

        private static Item from(InventoryBalance balance) {
            return new Item(
                    Long.toUnsignedString(balance.id()),
                    new Warehouse(
                            Long.toUnsignedString(balance.warehouseId()),
                            balance.warehouseCode(),
                            balance.warehouseName(),
                            balance.warehouseStatus()),
                    new Sku(
                            Long.toUnsignedString(balance.skuId()),
                            balance.skuCode(),
                            balance.skuStatus(),
                            Long.toUnsignedString(balance.productId()),
                            balance.productNo(),
                            balance.productTitle()),
                    balance.onHandQuantity(),
                    balance.reservedQuantity(),
                    balance.availableQuantity(),
                    balance.version(),
                    balance.updatedAt().toString());
        }
    }

    public record Warehouse(String id, String code, String name, String status) {
    }

    public record Sku(
            String id,
            String code,
            String status,
            String productId,
            String productNo,
            String productTitle) {
    }
}
