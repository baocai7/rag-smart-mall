package com.example.smartmall.trade.api;

import jakarta.validation.constraints.Size;

public record CancelOrderRequest(
        @Size(max = 255) String reason) {
}
