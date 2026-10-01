package com.example.smartmall.trade.api;

import com.example.smartmall.trade.domain.PaymentRecord;

public record PaymentResponse(
        String id,
        String paymentNo,
        String orderId,
        String method,
        String status,
        String amount,
        String externalTxnNo,
        String responseCode,
        String paidAt,
        String createdAt,
        String updatedAt) {

    static PaymentResponse from(PaymentRecord payment) {
        return new PaymentResponse(
                Long.toUnsignedString(payment.id()),
                payment.paymentNo(),
                Long.toUnsignedString(payment.orderId()),
                payment.method(),
                payment.status(),
                payment.amount().toPlainString(),
                payment.externalTxnNo(),
                payment.responseCode(),
                payment.paidAt() == null ? null : payment.paidAt().toString(),
                payment.createdAt().toString(),
                payment.updatedAt().toString());
    }
}
