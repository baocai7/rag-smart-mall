package com.example.smartmall.fulfillment.domain;

import java.time.Instant;
import java.util.List;

public record FulfillmentClaim(
        long shipmentId,
        String shipmentNo,
        long orderId,
        long warehouseId,
        String status,
        Instant claimedAt,
        List<Line> lines) {

    public FulfillmentClaim {
        lines = List.copyOf(lines);
    }

    public record Line(long orderItemId, int quantity) {
    }
}
