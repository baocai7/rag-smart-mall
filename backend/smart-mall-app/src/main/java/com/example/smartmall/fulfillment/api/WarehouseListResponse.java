package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.domain.WarehouseSummary;
import java.util.List;

public record WarehouseListResponse(List<Item> items) {

    static WarehouseListResponse from(List<WarehouseSummary> warehouses) {
        return new WarehouseListResponse(warehouses.stream().map(Item::from).toList());
    }

    public record Item(
            String id,
            String code,
            String name,
            String regionCode,
            String status) {

        private static Item from(WarehouseSummary warehouse) {
            return new Item(
                    Long.toUnsignedString(warehouse.id()),
                    warehouse.code(),
                    warehouse.name(),
                    warehouse.regionCode(),
                    warehouse.status());
        }
    }
}
