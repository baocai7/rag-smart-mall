package com.example.smartmall.catalog.api;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateProductRequest(
        JsonNode categoryId,
        JsonNode brandId,
        JsonNode title,
        JsonNode subtitle,
        JsonNode sellingPoints,
        JsonNode description,
        JsonNode servicePolicy,
        @NotNull @Min(0) Long version) {
}
