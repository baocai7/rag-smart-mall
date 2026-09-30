package com.example.smartmall.trade.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CreateCheckoutPreviewRequest(
        @NotBlank
        @Pattern(regexp = "[1-9][0-9]{0,19}", message = "must be a positive unsigned integer")
        String addressId) {
}
