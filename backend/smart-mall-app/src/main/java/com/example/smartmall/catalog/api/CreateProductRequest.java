package com.example.smartmall.catalog.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateProductRequest(
        @NotBlank @Size(max = 32) String productNo,
        @NotNull @Positive Long categoryId,
        @Positive Long brandId,
        @NotBlank @Size(max = 200) String title,
        @Size(max = 255) String subtitle,
        List<@NotBlank @Size(max = 200) String> sellingPoints,
        @Size(max = 200_000) String description,
        @Size(max = 10_000) String servicePolicy) {
}
