package com.example.smartmall.trade.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;

public record PaymentRecord(
        long id,
        long userId,
        String paymentNo,
        long orderId,
        String method,
        String status,
        BigDecimal amount,
        String idempotencyKey,
        String externalTxnNo,
        byte[] requestHash,
        String responseCode,
        Instant paidAt,
        Instant createdAt,
        Instant updatedAt) {

    public PaymentRecord {
        requestHash = requestHash.clone();
    }

    @Override
    public byte[] requestHash() {
        return requestHash.clone();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PaymentRecord that)) {
            return false;
        }
        return id == that.id
                && userId == that.userId
                && orderId == that.orderId
                && paymentNo.equals(that.paymentNo)
                && method.equals(that.method)
                && status.equals(that.status)
                && amount.equals(that.amount)
                && idempotencyKey.equals(that.idempotencyKey)
                && Objects.equals(externalTxnNo, that.externalTxnNo)
                && Arrays.equals(requestHash, that.requestHash)
                && Objects.equals(responseCode, that.responseCode)
                && Objects.equals(paidAt, that.paidAt)
                && createdAt.equals(that.createdAt)
                && updatedAt.equals(that.updatedAt);
    }

    @Override
    public int hashCode() {
        int result = Long.hashCode(id);
        result = 31 * result + Long.hashCode(userId);
        result = 31 * result + paymentNo.hashCode();
        result = 31 * result + Long.hashCode(orderId);
        result = 31 * result + method.hashCode();
        result = 31 * result + status.hashCode();
        result = 31 * result + amount.hashCode();
        result = 31 * result + idempotencyKey.hashCode();
        result = 31 * result + Objects.hashCode(externalTxnNo);
        result = 31 * result + Arrays.hashCode(requestHash);
        result = 31 * result + Objects.hashCode(responseCode);
        result = 31 * result + Objects.hashCode(paidAt);
        result = 31 * result + createdAt.hashCode();
        result = 31 * result + updatedAt.hashCode();
        return result;
    }
}
