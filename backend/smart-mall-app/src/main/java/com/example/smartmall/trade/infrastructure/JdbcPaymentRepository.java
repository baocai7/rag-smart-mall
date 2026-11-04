package com.example.smartmall.trade.infrastructure;

import com.example.smartmall.trade.domain.PaymentRecord;
import com.example.smartmall.trade.domain.PaymentRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPaymentRepository implements PaymentRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcPaymentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean canPayOwnOrder(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:pay-own'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public boolean canReadOwnOrder(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:read-own'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public Optional<PaymentRecord> findByIdempotencyKey(String idempotencyKey) {
        return first(jdbcTemplate.query(paymentSelect() + " WHERE p.idempotency_key = ?",
                this::mapPayment, idempotencyKey));
    }

    @Override
    public Optional<PaymentRecord> findLatestOwnedByOrder(long userId, long orderId) {
        return first(jdbcTemplate.query(paymentSelect() + """
                 WHERE p.order_id = ? AND o.user_id = ?
                 ORDER BY p.created_at DESC, p.id DESC
                 LIMIT 1
                """, this::mapPayment, orderId, userId));
    }

    @Override
    public boolean ownedOrderExists(long userId, long orderId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order
                WHERE id = ? AND user_id = ?
                """, Integer.class, orderId, userId);
        return count != null && count == 1;
    }

    @Override
    public Optional<PayableOrder> lockOwnedOrder(long userId, long orderId) {
        return first(jdbcTemplate.query("""
                SELECT id, order_no, status, payable_amount, paid_amount, version
                FROM mall_order
                WHERE id = ? AND user_id = ?
                FOR UPDATE
                """, (resultSet, rowNumber) -> new PayableOrder(
                resultSet.getLong("id"),
                resultSet.getString("order_no"),
                resultSet.getString("status"),
                resultSet.getBigDecimal("payable_amount"),
                resultSet.getBigDecimal("paid_amount"),
                resultSet.getInt("version")), orderId, userId));
    }

    @Override
    public void insertPayment(NewPayment payment) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_payment
                  (id, payment_no, order_id, method, status, amount,
                   idempotency_key, external_txn_no, request_hash, response_code, paid_at)
                VALUES (?, ?, ?, 'MOCK', ?, ?, ?, ?, ?, ?, ?)
                """, payment.id(), payment.paymentNo(), payment.orderId(), payment.status(),
                payment.amount(), payment.idempotencyKey(), payment.externalTxnNo(),
                payment.requestHash(), payment.responseCode(), timestamp(payment.paidAt())),
                "payment");
    }

    @Override
    public boolean markOrderPaid(long orderId, int expectedVersion, Instant paidAt) {
        return jdbcTemplate.update("""
                UPDATE mall_order
                SET status = 'PAID', paid_amount = payable_amount, paid_at = ?,
                    version = version + 1
                WHERE id = ? AND status = 'PENDING_PAYMENT' AND version = ?
                """, Timestamp.from(paidAt), orderId, expectedVersion) == 1;
    }

    @Override
    public void insertStatusLog(PaymentStatusLog statusLog) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order_status_log
                  (id, order_id, from_status, to_status, actor_user_id, actor_type,
                   accepted, reason, trace_id)
                VALUES (?, ?, 'PENDING_PAYMENT', 'PAID', ?, 'USER', 1, ?, ?)
                """, statusLog.id(), statusLog.orderId(), statusLog.actorUserId(),
                statusLog.reason(), statusLog.traceId()), "payment order status log");
    }

    private String paymentSelect() {
        return """
                SELECT p.id, o.user_id, p.payment_no, p.order_id, p.method, p.status,
                       p.amount, p.idempotency_key, p.external_txn_no, p.request_hash,
                       p.response_code, p.paid_at, p.created_at, p.updated_at
                FROM mall_payment p
                JOIN mall_order o ON o.id = p.order_id
                """;
    }

    private PaymentRecord mapPayment(ResultSet resultSet, int rowNumber) throws SQLException {
        return new PaymentRecord(
                resultSet.getLong("id"),
                resultSet.getLong("user_id"),
                resultSet.getString("payment_no"),
                resultSet.getLong("order_id"),
                resultSet.getString("method"),
                resultSet.getString("status"),
                resultSet.getBigDecimal("amount"),
                resultSet.getString("idempotency_key"),
                resultSet.getString("external_txn_no"),
                resultSet.getBytes("request_hash"),
                resultSet.getString("response_code"),
                instant(resultSet.getTimestamp("paid_at")),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getTimestamp("updated_at").toInstant());
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static <T> Optional<T> first(List<T> values) {
        return values.isEmpty() ? Optional.empty() : Optional.of(values.getFirst());
    }

    private static void requireSingleRow(int updated, String entity) {
        if (updated != 1) {
            throw new IllegalStateException("Expected one " + entity + " row, updated=" + updated);
        }
    }
}
