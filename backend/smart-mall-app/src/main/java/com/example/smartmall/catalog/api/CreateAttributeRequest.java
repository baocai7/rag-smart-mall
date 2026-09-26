package com.example.smartmall.catalog.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateAttributeRequest(
        @NotBlank @Size(max = 64) String code,
        @NotBlank @Size(max = 128) String name,
        @NotBlank @Size(max = 16) String valueType,
        @Size(max = 32) String unit,
        @Size(max = 100) List<@NotBlank @Size(max = 64) String> options) {
}
