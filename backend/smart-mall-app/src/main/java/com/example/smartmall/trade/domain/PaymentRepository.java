package com.example.smartmall.trade.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

public interface PaymentRepository {

    boolean canPayOwnOrder(long actorId);

    boolean canReadOwnOrder(long actorId);

    Optional<PaymentRecord> findByIdempotencyKey(String idempotencyKey);

    Optional<PaymentRecord> findLatestOwnedByOrder(long userId, long orderId);

    boolean ownedOrderExists(long userId, long orderId);

    Optional<PayableOrder> lockOwnedOrder(long userId, long orderId);

    void insertPayment(NewPayment payment);

    boolean markOrderPaid(long orderId, int expectedVersion, Instant paidAt);

    void insertStatusLog(PaymentStatusLog statusLog);

    record PayableOrder(
            long id,
            String orderNo,
            String status,
            BigDecimal payableAmount,
            BigDecimal paidAmount,
            int version) {
    }

    record NewPayment(
            long id,
            String paymentNo,
            long orderId,
            String status,
            BigDecimal amount,
            String idempotencyKey,
            String externalTxnNo,
            byte[] requestHash,
            String responseCode,
            Instant paidAt) {
    }

    record PaymentStatusLog(
            long id,
            long orderId,
            long actorUserId,
            String reason,
            String traceId) {
    }
}
