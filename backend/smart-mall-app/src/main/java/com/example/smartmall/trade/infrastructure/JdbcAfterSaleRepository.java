package com.example.smartmall.trade.infrastructure;

import com.example.smartmall.trade.domain.AfterSaleRecord;
import com.example.smartmall.trade.domain.AfterSaleRecord.AfterSaleEventRecord;
import com.example.smartmall.trade.domain.AfterSaleRecord.AfterSaleItemRecord;
import com.example.smartmall.trade.domain.AfterSaleRepository;
import com.example.smartmall.trade.domain.AfterSaleStatus;
import com.example.smartmall.trade.domain.AfterSaleType;
import com.example.smartmall.trade.domain.OrderStatus;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAfterSaleRepository implements AfterSaleRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcAfterSaleRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean canCreateOwnAfterSale(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id = u.id
                  JOIN sys_role r ON r.id = ur.role_id AND r.status = 'ACTIVE' AND r.role_code = 'CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id = r.id
                  JOIN sys_permission p ON p.id = rp.permission_id AND p.permission_code = 'after-sale:create-own'
                  WHERE u.id = ? AND u.status = 'ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public boolean canReadOwnOrder(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id = u.id
                  JOIN sys_role r ON r.id = ur.role_id AND r.status = 'ACTIVE' AND r.role_code = 'CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id = r.id
                  JOIN sys_permission p ON p.id = rp.permission_id AND p.permission_code = 'order:read-own'
                  WHERE u.id = ? AND u.status = 'ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public Optional<AfterSaleRecord> findById(long afterSaleId) {
        List<AfterSaleRecord> results = jdbcTemplate.query(
                "SELECT * FROM mall_after_sale WHERE id = ?",
                (rs, rowNum) -> mapRow(rs),
                afterSaleId);
        if (results.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(populateRelations(results.getFirst()));
    }

    @Override
    public Optional<AfterSaleRecord> findOwnedById(long userId, long afterSaleId) {
        List<AfterSaleRecord> results = jdbcTemplate.query(
                "SELECT * FROM mall_after_sale WHERE id = ? AND user_id = ?",
                (rs, rowNum) -> mapRow(rs),
                afterSaleId, userId);
        if (results.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(populateRelations(results.getFirst()));
    }

    @Override
    public List<AfterSaleRecord> findByOrderId(long orderId) {
        List<AfterSaleRecord> results = jdbcTemplate.query(
                "SELECT * FROM mall_after_sale WHERE order_id = ? ORDER BY id DESC",
                (rs, rowNum) -> mapRow(rs),
                orderId);
        List<AfterSaleRecord> full = new ArrayList<>(results.size());
        for (AfterSaleRecord record : results) {
            full.add(populateRelations(record));
        }
        return full;
    }

    @Override
    public List<AfterSaleRecord> findOwnedList(long userId, int page, int size) {
        int offset = Math.max(0, page) * Math.max(1, size);
        List<AfterSaleRecord> results = jdbcTemplate.query(
                "SELECT * FROM mall_after_sale WHERE user_id = ? ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> mapRow(rs),
                userId, size, offset);
        List<AfterSaleRecord> full = new ArrayList<>(results.size());
        for (AfterSaleRecord record : results) {
            full.add(populateRelations(record));
        }
        return full;
    }

    @Override
    public List<AfterSaleRecord> findAdminList(AfterSaleStatus status, int page, int size) {
        int offset = Math.max(0, page) * Math.max(1, size);
        String sql = status == null
                ? "SELECT * FROM mall_after_sale ORDER BY id DESC LIMIT ? OFFSET ?"
                : "SELECT * FROM mall_after_sale WHERE status = ? ORDER BY id DESC LIMIT ? OFFSET ?";
        List<AfterSaleRecord> results = status == null
                ? jdbcTemplate.query(sql, (rs, rowNum) -> mapRow(rs), size, offset)
                : jdbcTemplate.query(sql, (rs, rowNum) -> mapRow(rs), status.name(), size, offset);
        List<AfterSaleRecord> full = new ArrayList<>(results.size());
        for (AfterSaleRecord record : results) {
            full.add(populateRelations(record));
        }
        return full;
    }

    @Override
    public long countAdminList(AfterSaleStatus status) {
        String sql = status == null
                ? "SELECT COUNT(*) FROM mall_after_sale"
                : "SELECT COUNT(*) FROM mall_after_sale WHERE status = ?";
        Long count = status == null
                ? jdbcTemplate.queryForObject(sql, Long.class)
                : jdbcTemplate.queryForObject(sql, Long.class, status.name());
        return count == null ? 0 : count;
    }

    @Override
    public List<OrderItemDetail> findOrderItems(long orderId) {
        return jdbcTemplate.query("""
                SELECT id, order_id, product_id, sku_id, title_snapshot, unit_price, quantity, after_sale_qty, line_amount
                FROM mall_order_item
                WHERE order_id = ?
                ORDER BY id ASC
                """,
                (rs, rowNum) -> new OrderItemDetail(
                        rs.getLong("id"),
                        rs.getLong("order_id"),
                        rs.getLong("product_id"),
                        rs.getLong("sku_id"),
                        rs.getString("title_snapshot"),
                        rs.getBigDecimal("unit_price"),
                        rs.getInt("quantity"),
                        rs.getInt("after_sale_qty"),
                        rs.getBigDecimal("line_amount")
                ),
                orderId);
    }

    @Override
    public void insertAfterSale(
            long id,
            String afterSaleNo,
            long orderId,
            long userId,
            AfterSaleType type,
            AfterSaleStatus status,
            String reason,
            String description,
            BigDecimal requestedAmount,
            int version) {
        jdbcTemplate.update("""
                INSERT INTO mall_after_sale
                  (id, after_sale_no, order_id, user_id, type, status, reason, description, requested_amount, version)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, afterSaleNo, orderId, userId, type.name(), status.name(), reason, description, requestedAmount, version);
    }

    @Override
    public void insertItem(long afterSaleId, long orderItemId, int quantity, BigDecimal amount) {
        jdbcTemplate.update("""
                INSERT INTO mall_after_sale_item
                  (after_sale_id, order_item_id, quantity, amount)
                VALUES (?, ?, ?, ?)
                """,
                afterSaleId, orderItemId, quantity, amount);
    }

    @Override
    public void insertAttachment(long id, long afterSaleId, long fileId, int sortOrder) {
        jdbcTemplate.update("""
                INSERT INTO mall_after_sale_attachment
                  (id, after_sale_id, file_id, sort_order)
                VALUES (?, ?, ?, ?)
                """,
                id, afterSaleId, fileId, sortOrder);
    }

    @Override
    public void insertEvent(
            long id,
            long afterSaleId,
            AfterSaleStatus fromStatus,
            AfterSaleStatus toStatus,
            Long actorUserId,
            String note,
            String traceId) {
        jdbcTemplate.update("""
                INSERT INTO mall_after_sale_event
                  (id, after_sale_id, from_status, to_status, actor_user_id, note, trace_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                id,
                afterSaleId,
                fromStatus == null ? null : fromStatus.name(),
                toStatus.name(),
                actorUserId,
                note,
                traceId);
    }

    @Override
    public void updateOrderItemAfterSaleQty(long orderItemId, int additionalQty) {
        jdbcTemplate.update("""
                UPDATE mall_order_item
                SET after_sale_qty = after_sale_qty + ?
                WHERE id = ?
                """,
                additionalQty, orderItemId);
    }

    @Override
    public void revertOrderItemAfterSaleQty(long orderItemId, int quantityToRevert) {
        jdbcTemplate.update("""
                UPDATE mall_order_item
                SET after_sale_qty = GREATEST(0, CAST(after_sale_qty AS SIGNED) - ?)
                WHERE id = ?
                """,
                quantityToRevert, orderItemId);
    }

    @Override
    public void updateOrderStatus(long orderId, OrderStatus status) {
        jdbcTemplate.update("""
                UPDATE mall_order
                SET status = ?
                WHERE id = ?
                """,
                status.name(), orderId);
    }

    @Override
    public boolean updateReview(
            long afterSaleId,
            AfterSaleStatus status,
            BigDecimal approvedAmount,
            long reviewerId,
            String resultText,
            int expectedVersion) {
        int updated = jdbcTemplate.update("""
                UPDATE mall_after_sale
                SET status = ?, approved_amount = ?, reviewed_by = ?, reviewed_at = CURRENT_TIMESTAMP(3),
                    result_text = ?, version = version + 1
                WHERE id = ? AND version = ?
                """,
                status.name(), approvedAmount, reviewerId, resultText, afterSaleId, expectedVersion);
        return updated > 0;
    }

    @Override
    public boolean updateStatus(long afterSaleId, AfterSaleStatus status, int expectedVersion) {
        int updated = jdbcTemplate.update("""
                UPDATE mall_after_sale
                SET status = ?, version = version + 1
                WHERE id = ? AND version = ?
                """,
                status.name(), afterSaleId, expectedVersion);
        return updated > 0;
    }

    @Override
    public void replenishInventory(
            long logId,
            long warehouseId,
            long skuId,
            int quantity,
            long afterSaleId,
            long orderItemId,
            long orderId,
            long actorId,
            String afterSaleNo,
            String traceId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id, on_hand_qty, reserved_qty
                FROM mall_inventory
                WHERE warehouse_id = ? AND sku_id = ?
                FOR UPDATE
                """, warehouseId, skuId);

        int beforeOnHand = 0;
        int beforeReserved = 0;
        if (!rows.isEmpty()) {
            Map<String, Object> row = rows.getFirst();
            long invId = ((Number) row.get("id")).longValue();
            beforeOnHand = ((Number) row.get("on_hand_qty")).intValue();
            beforeReserved = ((Number) row.get("reserved_qty")).intValue();

            jdbcTemplate.update("""
                    UPDATE mall_inventory
                    SET on_hand_qty = on_hand_qty + ?, version = version + 1
                    WHERE id = ?
                    """, quantity, invId);
        } else {
            long newInvId = logId + 1000;
            jdbcTemplate.update("""
                    INSERT INTO mall_inventory
                      (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version)
                    VALUES (?, ?, ?, ?, 0, 0)
                    """, newInvId, warehouseId, skuId, quantity);
        }

        int afterOnHand = beforeOnHand + quantity;
        String idempotencyKey = "RETURN_IN:" + afterSaleId + ":" + orderItemId;
        String reason = "After-sale return receipt: " + afterSaleNo;

        jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'RETURN_IN', ?, ?, 0, ?, ?, ?, ?, ?, ?, ?)
                """,
                logId, warehouseId, skuId, orderId, idempotencyKey,
                quantity, beforeOnHand, afterOnHand, beforeReserved, beforeReserved,
                reason, actorId, traceId);
    }

    private AfterSaleRecord mapRow(ResultSet rs) throws SQLException {
        long id = rs.getLong("id");
        String afterSaleNo = rs.getString("after_sale_no");
        long orderId = rs.getLong("order_id");
        long userId = rs.getLong("user_id");
        AfterSaleType type = AfterSaleType.valueOf(rs.getString("type"));
        AfterSaleStatus status = AfterSaleStatus.valueOf(rs.getString("status"));
        String reason = rs.getString("reason");
        String description = rs.getString("description");
        BigDecimal requestedAmount = rs.getBigDecimal("requested_amount");
        BigDecimal approvedAmount = rs.getBigDecimal("approved_amount");
        long reviewedByLong = rs.getLong("reviewed_by");
        Long reviewedBy = rs.wasNull() ? null : reviewedByLong;
        Timestamp reviewedAtTs = rs.getTimestamp("reviewed_at");
        Instant reviewedAt = reviewedAtTs == null ? null : reviewedAtTs.toInstant();
        String resultText = rs.getString("result_text");
        int version = rs.getInt("version");
        Instant createdAt = rs.getTimestamp("created_at").toInstant();
        Instant updatedAt = rs.getTimestamp("updated_at").toInstant();

        return new AfterSaleRecord(
                id,
                afterSaleNo,
                orderId,
                userId,
                type,
                status,
                reason,
                description,
                requestedAmount,
                approvedAmount,
                reviewedBy,
                reviewedAt,
                resultText,
                version,
                createdAt,
                updatedAt,
                List.of(),
                List.of(),
                List.of()
        );
    }

    private AfterSaleRecord populateRelations(AfterSaleRecord record) {
        List<AfterSaleItemRecord> items = jdbcTemplate.query(
                "SELECT * FROM mall_after_sale_item WHERE after_sale_id = ?",
                (rs, rowNum) -> new AfterSaleItemRecord(
                        rs.getLong("after_sale_id"),
                        rs.getLong("order_item_id"),
                        rs.getInt("quantity"),
                        rs.getBigDecimal("amount")
                ),
                record.id());

        List<Long> attachments = jdbcTemplate.query(
                "SELECT file_id FROM mall_after_sale_attachment WHERE after_sale_id = ? ORDER BY sort_order ASC",
                (rs, rowNum) -> rs.getLong("file_id"),
                record.id());

        List<AfterSaleEventRecord> events = jdbcTemplate.query(
                "SELECT * FROM mall_after_sale_event WHERE after_sale_id = ? ORDER BY created_at ASC, id ASC",
                (rs, rowNum) -> {
                    String fromStatusStr = rs.getString("from_status");
                    AfterSaleStatus fromStatus = fromStatusStr == null ? null : AfterSaleStatus.valueOf(fromStatusStr);
                    AfterSaleStatus toStatus = AfterSaleStatus.valueOf(rs.getString("to_status"));
                    long actorIdLong = rs.getLong("actor_user_id");
                    Long actorUserId = rs.wasNull() ? null : actorIdLong;
                    return new AfterSaleEventRecord(
                            rs.getLong("id"),
                            rs.getLong("after_sale_id"),
                            fromStatus,
                            toStatus,
                            actorUserId,
                            rs.getString("note"),
                            rs.getString("trace_id"),
                            rs.getTimestamp("created_at").toInstant()
                    );
                },
                record.id());

        return new AfterSaleRecord(
                record.id(),
                record.afterSaleNo(),
                record.orderId(),
                record.userId(),
                record.type(),
                record.status(),
                record.reason(),
                record.description(),
                record.requestedAmount(),
                record.approvedAmount(),
                record.reviewedBy(),
                record.reviewedAt(),
                record.resultText(),
                record.version(),
                record.createdAt(),
                record.updatedAt(),
                items,
                attachments,
                events
        );
    }
}
