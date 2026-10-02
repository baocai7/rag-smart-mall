package com.example.smartmall.fulfillment.application;

import java.time.Instant;
import java.util.List;

public record FulfillmentClaimView(
        long shipmentId,
        String shipmentNo,
        String shipmentStatus,
        long orderId,
        String orderStatus,
        int orderVersion,
        long warehouseId,
        Instant claimedAt,
        List<Line> lines) {

    public FulfillmentClaimView {
        lines = List.copyOf(lines);
    }

    public record Line(long orderItemId, int quantity) {
    }
}
