package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.application.FulfillmentShipmentView;
import java.util.List;

public record FulfillmentShipmentResponse(
        String shipmentId,
        String shipmentStatus,
        int shipmentVersion,
        String orderId,
        String orderStatus,
        int orderVersion,
        String warehouseId,
        String carrierCode,
        String carrierName,
        String trackingNo,
        String shippedAt,
        List<InventoryChange> inventoryChanges) {

    static FulfillmentShipmentResponse from(FulfillmentShipmentView view) {
        return new FulfillmentShipmentResponse(
                Long.toUnsignedString(view.shipmentId()),
                view.shipmentStatus(),
                view.shipmentVersion(),
                Long.toUnsignedString(view.orderId()),
                view.orderStatus(),
                view.orderVersion(),
                Long.toUnsignedString(view.warehouseId()),
                view.carrierCode(),
                view.carrierName(),
                view.trackingNo(),
                view.shippedAt().toString(),
                view.inventoryChanges().stream().map(InventoryChange::from).toList());
    }

    public record InventoryChange(
            String skuId,
            int quantity,
            int beforeOnHand,
            int afterOnHand,
            int beforeReserved,
            int afterReserved,
            int version) {

        private static InventoryChange from(
                FulfillmentShipmentView.InventoryChange change) {
            return new InventoryChange(
                    Long.toUnsignedString(change.skuId()),
                    change.quantity(),
                    change.beforeOnHand(),
                    change.afterOnHand(),
                    change.beforeReserved(),
                    change.afterReserved(),
                    change.version());
        }
    }
}
