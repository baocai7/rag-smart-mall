package com.example.smartmall.trade.infrastructure;

import com.example.smartmall.trade.domain.OrderLifecycleRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcOrderLifecycleRepository implements OrderLifecycleRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcOrderLifecycleRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean canCancelOwnOrder(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:cancel-own'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public boolean canConfirmOwnOrder(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:confirm-own'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public Optional<LockedOrder> lockOwnedOrder(long userId, long orderId) {
        List<LockedOrder> rows = jdbcTemplate.query("""
                SELECT id, order_no, status, version, cancel_reason, completed_at, created_at
                FROM mall_order
                WHERE id = ? AND user_id = ?
                FOR UPDATE
                """, this::mapLockedOrder, orderId, userId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public Optional<LockedOrder> lockOrder(long orderId) {
        List<LockedOrder> rows = jdbcTemplate.query("""
                SELECT id, order_no, status, version, cancel_reason, completed_at, created_at
                FROM mall_order
                WHERE id = ?
                FOR UPDATE
                """, this::mapLockedOrder, orderId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public List<Long> findExpiredPendingOrderIds(Instant cutoff, int batchSize) {
        return jdbcTemplate.query("""
                SELECT id
                FROM mall_order
                WHERE status = 'PENDING_PAYMENT' AND created_at <= ?
                ORDER BY created_at, id
                LIMIT ?
                """, (resultSet, rowNumber) -> resultSet.getLong("id"),
                Timestamp.from(cutoff), batchSize);
    }

    @Override
    public List<ReservationAllocation> findOutstandingReservations(long orderId) {
        return jdbcTemplate.query("""
                SELECT warehouse_id, sku_id, SUM(delta_reserved) AS outstanding_quantity
                FROM mall_inventory_log
                WHERE order_id = ?
                GROUP BY warehouse_id, sku_id
                HAVING SUM(delta_reserved) > 0
                ORDER BY warehouse_id, sku_id
                """, (resultSet, rowNumber) -> new ReservationAllocation(
                resultSet.getLong("warehouse_id"),
                resultSet.getLong("sku_id"),
                resultSet.getInt("outstanding_quantity")), orderId);
    }

    @Override
    public Optional<InventoryBalance> lockInventory(long warehouseId, long skuId) {
        List<InventoryBalance> rows = jdbcTemplate.query("""
                SELECT id, warehouse_id, sku_id, on_hand_qty, reserved_qty
                FROM mall_inventory
                WHERE warehouse_id = ? AND sku_id = ?
                FOR UPDATE
                """, (resultSet, rowNumber) -> new InventoryBalance(
                resultSet.getLong("id"),
                resultSet.getLong("warehouse_id"),
                resultSet.getLong("sku_id"),
                resultSet.getInt("on_hand_qty"),
                resultSet.getInt("reserved_qty")), warehouseId, skuId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public void releaseInventory(long inventoryId, int quantity) {
        requireSingleRow(jdbcTemplate.update("""
                UPDATE mall_inventory
                SET reserved_qty = reserved_qty - ?,
                    version = version + 1
                WHERE id = ? AND reserved_qty >= ?
                """, quantity, inventoryId, quantity), "inventory release");
    }

    @Override
    public void insertInventoryRelease(InventoryRelease release) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'RELEASE', ?, 0, ?, ?, ?, ?, ?, ?, ?, ?)
                """, release.id(), release.warehouseId(), release.skuId(), release.orderId(),
                release.idempotencyKey(), -release.quantity(), release.onHandQuantity(),
                release.onHandQuantity(), release.beforeReservedQuantity(),
                release.beforeReservedQuantity() - release.quantity(), release.reason(),
                release.actorUserId(), release.traceId()), "inventory release log");
    }

    @Override
    public boolean cancelOrder(long orderId, int expectedVersion, String reason) {
        return jdbcTemplate.update("""
                UPDATE mall_order
                SET status = 'CANCELLED', cancel_reason = ?, version = version + 1
                WHERE id = ? AND status = 'PENDING_PAYMENT' AND version = ?
                """, reason, orderId, expectedVersion) == 1;
    }

    @Override
    public boolean completeOrder(long orderId, int expectedVersion, Instant completedAt) {
        return jdbcTemplate.update("""
                UPDATE mall_order
                SET status = 'COMPLETED', completed_at = ?, version = version + 1
                WHERE id = ? AND status = 'SHIPPED' AND version = ?
                """, Timestamp.from(completedAt), orderId, expectedVersion) == 1;
    }

    @Override
    public boolean startPicking(long orderId, int expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE mall_order
                SET status = 'PICKING', version = version + 1
                WHERE id = ? AND status = 'PAID' AND version = ?
                """, orderId, expectedVersion) == 1;
    }

    @Override
    public boolean shipOrder(long orderId, int expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE mall_order
                SET status = 'SHIPPED', version = version + 1
                WHERE id = ? AND status = 'PICKING' AND version = ?
                """, orderId, expectedVersion) == 1;
    }

    @Override
    public void insertStatusTransition(StatusTransition transition) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order_status_log
                  (id, order_id, from_status, to_status, actor_user_id, actor_type,
                   accepted, reason, trace_id)
                VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)
                """, transition.id(), transition.orderId(), transition.fromStatus(),
                transition.toStatus(), transition.actorUserId(), transition.actorType(),
                transition.reason(), transition.traceId()), "order status transition");
    }

    private static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }

    private LockedOrder mapLockedOrder(java.sql.ResultSet resultSet, int rowNumber)
            throws java.sql.SQLException {
        return new LockedOrder(
                resultSet.getLong("id"),
                resultSet.getString("order_no"),
                resultSet.getString("status"),
                resultSet.getInt("version"),
                resultSet.getString("cancel_reason"),
                instant(resultSet.getTimestamp("completed_at")),
                resultSet.getTimestamp("created_at").toInstant());
    }

    private static void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw new IllegalStateException(
                    "Expected one row while writing " + operation + ", affected=" + affectedRows);
        }
    }
}
