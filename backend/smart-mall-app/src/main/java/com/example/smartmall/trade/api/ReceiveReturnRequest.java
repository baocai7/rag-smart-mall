package com.example.smartmall.trade.api;

import jakarta.validation.constraints.NotBlank;

public record ReceiveReturnRequest(
        @NotBlank String warehouseId
) {}
