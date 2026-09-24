package com.example.smartmall.catalog.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateCategoryStatusRequest(
        @NotNull Boolean enabled,
        @NotNull @Min(0) Long version) {
}
