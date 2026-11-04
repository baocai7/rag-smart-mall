package com.example.smartmall.trade.api;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

public record ReviewAfterSaleRequest(
        @NotBlank String action,
        BigDecimal approvedAmount,
        String resultText
) {}
