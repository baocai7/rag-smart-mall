package com.example.smartmall.fulfillment.domain;

import java.util.Optional;

/** Current database authorization; authentication caches do not grant warehouse scope. */
public interface InventoryManagementAccess {
    Optional<WarehouseAccessScope> findCurrentScope(long userId);
}
