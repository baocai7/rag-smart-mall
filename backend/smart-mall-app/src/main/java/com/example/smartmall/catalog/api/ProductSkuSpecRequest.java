package com.example.smartmall.catalog.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ProductSkuSpecRequest(
        @NotNull @Positive Long attributeId,
        @NotBlank @Size(max = 255) String value) {
}
