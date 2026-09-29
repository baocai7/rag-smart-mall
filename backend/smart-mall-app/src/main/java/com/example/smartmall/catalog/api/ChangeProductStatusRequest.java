package com.example.smartmall.catalog.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record ChangeProductStatusRequest(
        @NotBlank String status,
        @NotNull @PositiveOrZero Long version) {
}
