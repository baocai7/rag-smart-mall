package com.example.smartmall.trade.application;

import com.example.smartmall.trade.domain.PaymentRecord;

public record PaymentResult(
        PaymentRecord payment,
        boolean replayed) {
}
