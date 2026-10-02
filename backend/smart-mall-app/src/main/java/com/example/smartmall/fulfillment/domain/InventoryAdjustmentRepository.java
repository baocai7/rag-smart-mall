package com.example.smartmall.fulfillment.domain;

import java.util.Optional;

public interface InventoryAdjustmentRepository {

    Optional<InventoryAdjustment> findByIdempotencyKey(String idempotencyKey);

    Optional<LockedInventoryBalance> lockAccessibleInventory(
            WarehouseAccessScope scope, long inventoryId);

    boolean updateOnHand(long inventoryId, int expectedVersion, int deltaOnHand);

    void insertAdjustment(InventoryAdjustment adjustment);
}
