package com.example.smartmall.fulfillment.infrastructure;

import com.example.smartmall.fulfillment.domain.InventoryAdjustment;
import com.example.smartmall.fulfillment.domain.InventoryAdjustmentRepository;
import com.example.smartmall.fulfillment.domain.LockedInventoryBalance;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcInventoryAdjustmentRepository implements InventoryAdjustmentRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcInventoryAdjustmentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<InventoryAdjustment> findByIdempotencyKey(String idempotencyKey) {
        List<InventoryAdjustment> values = jdbcTemplate.query("""
                SELECT l.id,
                       i.id AS inventory_id,
                       l.warehouse_id,
                       l.sku_id,
                       l.idempotency_key,
                       l.request_hash,
                       l.delta_on_hand,
                       l.before_on_hand,
                       l.after_on_hand,
                       l.after_reserved,
                       l.before_version,
                       l.after_version,
                       l.reason,
                       l.actor_user_id,
                       l.trace_id,
                       l.created_at
                FROM mall_inventory_log l
                JOIN mall_inventory i
                  ON i.warehouse_id = l.warehouse_id AND i.sku_id = l.sku_id
                WHERE l.idempotency_key = ? AND l.biz_type = 'ADJUST'
                """, this::mapAdjustment, idempotencyKey);
        return values.isEmpty() ? Optional.empty() : Optional.of(values.getFirst());
    }

    @Override
    public Optional<LockedInventoryBalance> lockAccessibleInventory(
            WarehouseAccessScope scope, long inventoryId) {
        List<Object> arguments = new ArrayList<>();
        arguments.add(inventoryId);
        String scopeSql = "";
        if (!scope.allWarehouses()) {
            scopeSql = """
                    AND EXISTS (
                      SELECT 1
                      FROM sys_user_warehouse uw
                      WHERE uw.user_id = ? AND uw.warehouse_id = i.warehouse_id
                    )
                    """;
            arguments.add(scope.userId());
        }
        List<LockedInventoryBalance> values = jdbcTemplate.query("""
                SELECT i.id, i.warehouse_id, i.sku_id,
                       i.on_hand_qty, i.reserved_qty, i.version
                FROM mall_inventory i
                WHERE i.id = ?
                """ + scopeSql + " FOR UPDATE",
                (resultSet, rowNumber) -> new LockedInventoryBalance(
                        resultSet.getLong("id"),
                        resultSet.getLong("warehouse_id"),
                        resultSet.getLong("sku_id"),
                        resultSet.getInt("on_hand_qty"),
                        resultSet.getInt("reserved_qty"),
                        resultSet.getInt("version")),
                arguments.toArray());
        return values.isEmpty() ? Optional.empty() : Optional.of(values.getFirst());
    }

    @Override
    public boolean updateOnHand(long inventoryId, int expectedVersion, int deltaOnHand) {
        return jdbcTemplate.update("""
                UPDATE mall_inventory
                SET on_hand_qty = on_hand_qty + ?, version = version + 1
                WHERE id = ? AND version = ?
                  AND CAST(on_hand_qty AS SIGNED) + ? >= CAST(reserved_qty AS SIGNED)
                """, deltaOnHand, inventoryId, expectedVersion, deltaOnHand) == 1;
    }

    @Override
    public void insertAdjustment(InventoryAdjustment adjustment) {
        int inserted = jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, biz_type, idempotency_key, request_hash,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, before_version, after_version,
                   reason, actor_user_id, trace_id, created_at)
                VALUES (?, ?, ?, 'ADJUST', ?, ?, ?, 0, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                adjustment.ledgerId(),
                adjustment.warehouseId(),
                adjustment.skuId(),
                adjustment.idempotencyKey(),
                adjustment.requestHash(),
                adjustment.deltaOnHand(),
                adjustment.beforeOnHand(),
                adjustment.afterOnHand(),
                adjustment.reservedQuantity(),
                adjustment.reservedQuantity(),
                adjustment.beforeVersion(),
                adjustment.afterVersion(),
                adjustment.reason(),
                adjustment.actorUserId(),
                adjustment.traceId(),
                Timestamp.valueOf(adjustment.createdAt()));
        if (inserted != 1) {
            throw new IllegalStateException("Expected one inventory adjustment log row.");
        }
    }

    private InventoryAdjustment mapAdjustment(ResultSet resultSet, int rowNumber)
            throws SQLException {
        return new InventoryAdjustment(
                resultSet.getLong("id"),
                resultSet.getLong("inventory_id"),
                resultSet.getLong("warehouse_id"),
                resultSet.getLong("sku_id"),
                resultSet.getString("idempotency_key"),
                resultSet.getBytes("request_hash"),
                resultSet.getInt("delta_on_hand"),
                resultSet.getInt("before_on_hand"),
                resultSet.getInt("after_on_hand"),
                resultSet.getInt("after_reserved"),
                resultSet.getInt("before_version"),
                resultSet.getInt("after_version"),
                resultSet.getString("reason"),
                resultSet.getLong("actor_user_id"),
                resultSet.getString("trace_id"),
                resultSet.getTimestamp("created_at").toLocalDateTime());
    }
}
