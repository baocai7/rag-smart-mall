package com.example.smartmall.catalog.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateProductSkuRequest(
        @NotBlank @Size(max = 64) String skuCode,
        @Size(max = 64) String barcode,
        @NotNull @Size(max = 20) List<@Valid ProductSkuSpecRequest> specs,
        @NotBlank @Size(max = 32) String salePrice,
        @Size(max = 32) String marketPrice,
        @NotNull @Min(0) Integer weightGrams,
        Boolean enabled,
        @Min(0) Integer sort,
        @NotNull @Min(0) Long productVersion) {
}
