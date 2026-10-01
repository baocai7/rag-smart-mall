package com.example.smartmall.trade.api;

import jakarta.validation.constraints.NotBlank;

public record MockPaymentRequest(
        @NotBlank String orderId,
        @NotBlank String result) {
}
