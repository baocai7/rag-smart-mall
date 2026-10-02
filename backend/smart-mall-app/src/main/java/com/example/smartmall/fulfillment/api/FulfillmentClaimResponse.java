package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.application.FulfillmentClaimView;
import java.util.List;

public record FulfillmentClaimResponse(
        String shipmentId,
        String shipmentNo,
        String shipmentStatus,
        String orderId,
        String orderStatus,
        int orderVersion,
        String warehouseId,
        String claimedAt,
        List<Line> lines) {

    static FulfillmentClaimResponse from(FulfillmentClaimView view) {
        return new FulfillmentClaimResponse(
                Long.toUnsignedString(view.shipmentId()),
                view.shipmentNo(),
                view.shipmentStatus(),
                Long.toUnsignedString(view.orderId()),
                view.orderStatus(),
                view.orderVersion(),
                Long.toUnsignedString(view.warehouseId()),
                view.claimedAt().toString(),
                view.lines().stream().map(Line::from).toList());
    }

    public record Line(String orderItemId, int quantity) {
        private static Line from(FulfillmentClaimView.Line line) {
            return new Line(Long.toUnsignedString(line.orderItemId()), line.quantity());
        }
    }
}
