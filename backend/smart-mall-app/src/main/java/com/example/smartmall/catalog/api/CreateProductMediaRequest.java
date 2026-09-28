package com.example.smartmall.catalog.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateProductMediaRequest(
        @NotBlank String fileId,
        @NotBlank @Size(max = 16) String mediaType,
        @NotNull Boolean main,
        @NotNull @Min(0) Integer sort,
        @Size(max = 255) String altText,
        @NotNull @Min(0) Long productVersion) {
}
