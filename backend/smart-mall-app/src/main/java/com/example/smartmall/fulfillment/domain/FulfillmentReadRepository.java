package com.example.smartmall.fulfillment.domain;

import java.util.List;

public interface FulfillmentReadRepository {

    List<WarehouseSummary> findWarehouses(WarehouseAccessScope scope);

    InventoryBalancePage findInventory(
            WarehouseAccessScope scope, InventorySearchQuery query);

    boolean canReadInventory(WarehouseAccessScope scope, long inventoryId);

    InventoryLedgerPage findInventoryLedger(
            WarehouseAccessScope scope, long inventoryId, int page, int size);
}
