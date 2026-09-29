package com.example.smartmall.trade.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AddCartItemRequest(
        @NotNull @Positive Long skuId,
        @NotNull @Min(1) @Max(99) Integer quantity) {
}
