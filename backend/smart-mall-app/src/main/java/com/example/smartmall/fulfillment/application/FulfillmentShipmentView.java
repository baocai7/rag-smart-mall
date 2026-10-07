package com.example.smartmall.fulfillment.application;

import java.time.Instant;
import java.util.List;

public record FulfillmentShipmentView(
        long shipmentId,
        String shipmentStatus,
        int shipmentVersion,
        long orderId,
        String orderStatus,
        int orderVersion,
        long warehouseId,
        String carrierCode,
        String carrierName,
        String trackingNo,
        Instant shippedAt,
        List<InventoryChange> inventoryChanges) {

    public FulfillmentShipmentView {
        inventoryChanges = List.copyOf(inventoryChanges);
    }

    public record InventoryChange(
            long skuId,
            int quantity,
            int beforeOnHand,
            int afterOnHand,
            int beforeReserved,
            int afterReserved,
            int version) {
    }
}
