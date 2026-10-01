package com.example.smartmall.trade.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateOrderRequest(
        @NotBlank
        @Size(min = 1, max = 128)
        String previewToken,
        @NotBlank
        @Pattern(regexp = "[1-9][0-9]{0,19}", message = "must be a positive unsigned integer")
        String addressId,
        @Size(max = 100)
        String remark) {
}
