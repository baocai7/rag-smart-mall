package com.example.smartmall.fulfillment.infrastructure;

import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcFulfillmentShipmentRepository implements FulfillmentShipmentRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcFulfillmentShipmentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<ShipmentReference> findShipment(long shipmentId) {
        List<ShipmentReference> rows = jdbcTemplate.query("""
                SELECT id, order_id, warehouse_id
                FROM mall_shipment
                WHERE id = ?
                """, (resultSet, rowNumber) -> new ShipmentReference(
                resultSet.getLong("id"),
                resultSet.getLong("order_id"),
                resultSet.getLong("warehouse_id")), shipmentId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public Optional<LockedShipment> lockShipment(long shipmentId) {
        List<LockedShipment> rows = jdbcTemplate.query("""
                SELECT id, order_id, warehouse_id, status, version
                FROM mall_shipment
                WHERE id = ?
                FOR UPDATE
                """, (resultSet, rowNumber) -> new LockedShipment(
                resultSet.getLong("id"),
                resultSet.getLong("order_id"),
                resultSet.getLong("warehouse_id"),
                resultSet.getString("status"),
                resultSet.getInt("version")), shipmentId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public List<ShipmentLine> findShipmentLines(long shipmentId) {
        return jdbcTemplate.query("""
                SELECT si.order_item_id, oi.sku_id, si.quantity
                FROM mall_shipment_item si
                JOIN mall_order_item oi ON oi.id = si.order_item_id
                WHERE si.shipment_id = ?
                ORDER BY oi.sku_id, si.order_item_id
                """, (resultSet, rowNumber) -> new ShipmentLine(
                resultSet.getLong("order_item_id"),
                resultSet.getLong("sku_id"),
                resultSet.getInt("quantity")), shipmentId);
    }

    @Override
    public Optional<LockedInventory> lockInventory(long warehouseId, long skuId) {
        List<LockedInventory> rows = jdbcTemplate.query("""
                SELECT id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version
                FROM mall_inventory
                WHERE warehouse_id = ? AND sku_id = ?
                FOR UPDATE
                """, (resultSet, rowNumber) -> new LockedInventory(
                resultSet.getLong("id"),
                resultSet.getLong("warehouse_id"),
                resultSet.getLong("sku_id"),
                resultSet.getInt("on_hand_qty"),
                resultSet.getInt("reserved_qty"),
                resultSet.getInt("version")), warehouseId, skuId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public boolean deductInventory(
            long inventoryId, int expectedVersion, int quantity) {
        return jdbcTemplate.update("""
                UPDATE mall_inventory
                SET on_hand_qty = on_hand_qty - ?,
                    reserved_qty = reserved_qty - ?,
                    version = version + 1
                WHERE id = ? AND version = ?
                  AND on_hand_qty >= ? AND reserved_qty >= ?
                """, quantity, quantity, inventoryId, expectedVersion,
                quantity, quantity) == 1;
    }

    @Override
    public void insertInventoryDeduction(InventoryDeduction deduction) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'SHIP_DEDUCT', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, deduction.id(), deduction.warehouseId(), deduction.skuId(),
                deduction.orderId(), deduction.idempotencyKey(), -deduction.quantity(),
                -deduction.quantity(), deduction.beforeOnHand(),
                deduction.beforeOnHand() - deduction.quantity(),
                deduction.beforeReserved(),
                deduction.beforeReserved() - deduction.quantity(),
                "Shipment inventory deduction", deduction.actorUserId(),
                deduction.traceId()), "shipment inventory log");
    }

    @Override
    public boolean addShippedQuantity(long orderItemId, int quantity) {
        return jdbcTemplate.update("""
                UPDATE mall_order_item
                SET shipped_qty = shipped_qty + ?
                WHERE id = ? AND shipped_qty + ? <= quantity
                """, quantity, orderItemId, quantity) == 1;
    }

    @Override
    public boolean markShipmentShipped(
            long shipmentId,
            int expectedVersion,
            String carrierCode,
            String carrierName,
            String trackingNo,
            Instant shippedAt) {
        return jdbcTemplate.update("""
                UPDATE mall_shipment
                SET status = 'SHIPPED', carrier_code = ?, carrier_name = ?,
                    tracking_no = ?, shipped_at = ?, version = version + 1
                WHERE id = ? AND status = 'PICKING' AND version = ?
                """, carrierCode, carrierName, trackingNo, Timestamp.from(shippedAt),
                shipmentId, expectedVersion) == 1;
    }

    @Override
    public void insertShipmentEvent(ShipmentEvent event) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_shipment_event
                  (id, shipment_id, event_type, event_time, description,
                   location, visible_to_user, source)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, event.id(), event.shipmentId(), event.eventType(),
                Timestamp.from(event.eventTime()), event.description(), event.location(),
                event.visibleToUser(), event.source()), "shipment event");
    }

    @Override
    public Optional<ShipmentEvent> findDuplicateShipmentEvent(
            long shipmentId,
            String eventType,
            Instant eventTime,
            String location,
            String description,
            boolean visibleToUser,
            String source) {
        List<ShipmentEvent> rows = jdbcTemplate.query("""
                SELECT id, shipment_id, event_type, event_time, location, description,
                       visible_to_user, source
                FROM mall_shipment_event
                WHERE shipment_id = ? AND event_type = ? AND event_time = ?
                  AND description = ? AND visible_to_user = ? AND source = ?
                  AND (location = ? OR (location IS NULL AND ? IS NULL))
                ORDER BY id
                LIMIT 1
                """, (resultSet, rowNumber) -> shipmentEvent(resultSet), shipmentId,
                eventType, Timestamp.from(eventTime), description, visibleToUser, source,
                location, location);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public Optional<ShipmentEvent> findLatestShipmentEvent(long shipmentId) {
        List<ShipmentEvent> rows = jdbcTemplate.query("""
                SELECT id, shipment_id, event_type, event_time, location, description,
                       visible_to_user, source
                FROM mall_shipment_event
                WHERE shipment_id = ?
                ORDER BY event_time DESC, id DESC
                LIMIT 1
                """, (resultSet, rowNumber) -> shipmentEvent(resultSet), shipmentId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public boolean hasOutstandingReservations(long orderId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM (
                  SELECT warehouse_id, sku_id
                  FROM mall_inventory_log
                  WHERE order_id = ?
                  GROUP BY warehouse_id, sku_id
                  HAVING SUM(delta_reserved) > 0
                ) outstanding
                """, Integer.class, orderId);
        return count != null && count > 0;
    }

    private static void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw new IllegalStateException(
                    "Expected one row while writing " + operation + ", affected="
                            + affectedRows);
        }
    }

    private static ShipmentEvent shipmentEvent(
            java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new ShipmentEvent(
                resultSet.getLong("id"),
                resultSet.getLong("shipment_id"),
                resultSet.getString("event_type"),
                resultSet.getTimestamp("event_time").toInstant(),
                resultSet.getString("location"),
                resultSet.getString("description"),
                resultSet.getBoolean("visible_to_user"),
                resultSet.getString("source"));
    }
}
