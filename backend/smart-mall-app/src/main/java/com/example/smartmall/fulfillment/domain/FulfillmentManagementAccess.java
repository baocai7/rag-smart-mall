package com.example.smartmall.fulfillment.domain;

import java.util.Optional;

public interface FulfillmentManagementAccess {
    Optional<WarehouseAccessScope> findCurrentScope(long userId);

    Optional<WarehouseAccessScope> findMockLogisticsScope(long userId);
}
