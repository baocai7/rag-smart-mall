package com.example.smartmall.fulfillment.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface FulfillmentShipmentRepository {

    Optional<ShipmentReference> findShipment(long shipmentId);

    Optional<LockedShipment> lockShipment(long shipmentId);

    List<ShipmentLine> findShipmentLines(long shipmentId);

    Optional<LockedInventory> lockInventory(long warehouseId, long skuId);

    boolean deductInventory(long inventoryId, int expectedVersion, int quantity);

    void insertInventoryDeduction(InventoryDeduction deduction);

    boolean addShippedQuantity(long orderItemId, int quantity);

    boolean markShipmentShipped(
            long shipmentId,
            int expectedVersion,
            String carrierCode,
            String carrierName,
            String trackingNo,
            Instant shippedAt);

    void insertShipmentEvent(ShipmentEvent event);

    Optional<ShipmentEvent> findDuplicateShipmentEvent(
            long shipmentId,
            String eventType,
            Instant eventTime,
            String location,
            String description,
            boolean visibleToUser,
            String source);

    Optional<ShipmentEvent> findLatestShipmentEvent(long shipmentId);

    boolean hasOutstandingReservations(long orderId);

    record ShipmentReference(long id, long orderId, long warehouseId) {
    }

    record LockedShipment(
            long id,
            long orderId,
            long warehouseId,
            String status,
            int version) {
    }

    record ShipmentLine(long orderItemId, long skuId, int quantity) {
    }

    record LockedInventory(
            long id,
            long warehouseId,
            long skuId,
            int onHandQuantity,
            int reservedQuantity,
            int version) {
    }

    record InventoryDeduction(
            long id,
            long inventoryId,
            long warehouseId,
            long skuId,
            long orderId,
            int quantity,
            int beforeOnHand,
            int beforeReserved,
            Long actorUserId,
            String traceId,
            String idempotencyKey) {
    }

    record ShipmentEvent(
            long id,
            long shipmentId,
            String eventType,
            Instant eventTime,
            String location,
            String description,
            boolean visibleToUser,
            String source) {
    }
}
