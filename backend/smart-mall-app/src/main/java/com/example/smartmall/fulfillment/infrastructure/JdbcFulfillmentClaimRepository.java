package com.example.smartmall.fulfillment.infrastructure;

import com.example.smartmall.fulfillment.domain.FulfillmentClaim;
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcFulfillmentClaimRepository implements FulfillmentClaimRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcFulfillmentClaimRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean canAccessWarehouse(WarehouseAccessScope scope, long warehouseId) {
        String scopeSql = scope.allWarehouses() ? "" : """
                AND EXISTS (
                  SELECT 1
                  FROM sys_user_warehouse uw
                  WHERE uw.user_id = ? AND uw.warehouse_id = w.id
                )
                """;
        List<Object> arguments = new java.util.ArrayList<>();
        arguments.add(warehouseId);
        if (!scope.allWarehouses()) {
            arguments.add(scope.userId());
        }
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_warehouse w
                WHERE w.id = ? AND w.status = 'ENABLED'
                """ + scopeSql, Integer.class, arguments.toArray());
        return count != null && count == 1;
    }

    @Override
    public Optional<Long> findExistingClaim(long orderId, long warehouseId) {
        List<Long> rows = jdbcTemplate.query("""
                SELECT id
                FROM mall_shipment
                WHERE order_id = ? AND warehouse_id = ?
                ORDER BY id
                LIMIT 1
                FOR UPDATE
                """, (resultSet, rowNumber) -> resultSet.getLong("id"),
                orderId, warehouseId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public List<FulfillmentClaim.Line> findOutstandingLines(
            long orderId, long warehouseId) {
        return jdbcTemplate.query("""
                SELECT oi.id AS order_item_id,
                       reserve.remaining_quantity
                FROM (
                  SELECT sku_id, SUM(delta_reserved) AS remaining_quantity
                  FROM mall_inventory_log
                  WHERE order_id = ? AND warehouse_id = ?
                  GROUP BY sku_id
                  HAVING SUM(delta_reserved) > 0
                ) reserve
                JOIN mall_order_item oi
                  ON oi.order_id = ? AND oi.sku_id = reserve.sku_id
                ORDER BY oi.id
                """, (resultSet, rowNumber) -> new FulfillmentClaim.Line(
                resultSet.getLong("order_item_id"),
                resultSet.getInt("remaining_quantity")),
                orderId, warehouseId, orderId);
    }

    @Override
    public void insertClaim(FulfillmentClaim claim) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_shipment
                  (id, shipment_no, order_id, warehouse_id, status, created_at)
                VALUES (?, ?, ?, ?, 'PICKING', ?)
                """, claim.shipmentId(), claim.shipmentNo(), claim.orderId(),
                claim.warehouseId(), Timestamp.from(claim.claimedAt())), "fulfillment claim");

        jdbcTemplate.batchUpdate("""
                INSERT INTO mall_shipment_item
                  (shipment_id, order_item_id, quantity)
                VALUES (?, ?, ?)
                """, claim.lines(), claim.lines().size(),
                (PreparedStatement statement, FulfillmentClaim.Line line) -> {
                    statement.setLong(1, claim.shipmentId());
                    statement.setLong(2, line.orderItemId());
                    statement.setInt(3, line.quantity());
                });
    }

    private static void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw new IllegalStateException(
                    "Expected one row while writing " + operation + ", affected="
                            + affectedRows);
        }
    }
}
