package com.example.smartmall.fulfillment.domain;

import java.util.List;
import java.util.Optional;

public interface FulfillmentClaimRepository {

    boolean canAccessWarehouse(WarehouseAccessScope scope, long warehouseId);

    Optional<Long> findExistingClaim(long orderId, long warehouseId);

    List<FulfillmentClaim.Line> findOutstandingLines(long orderId, long warehouseId);

    void insertClaim(FulfillmentClaim claim);
}
