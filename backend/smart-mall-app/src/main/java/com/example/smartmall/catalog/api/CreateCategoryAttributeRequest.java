package com.example.smartmall.catalog.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateCategoryAttributeRequest(
        @NotBlank String attributeId,
        @NotNull Boolean required,
        @NotNull Boolean sku,
        @NotNull @Min(0) Integer sortOrder) {
}
