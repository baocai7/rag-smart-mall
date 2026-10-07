package com.example.smartmall.fulfillment.domain;

import java.util.Optional;

public interface ShipmentTimelineRepository {

    Optional<ShipmentTimeline> findLatestForOrder(long orderId);
}
