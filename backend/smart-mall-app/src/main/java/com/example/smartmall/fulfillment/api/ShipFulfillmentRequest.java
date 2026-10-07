package com.example.smartmall.fulfillment.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ShipFulfillmentRequest(
        @NotBlank @Size(max = 32)
        @Pattern(regexp = "[A-Za-z0-9_-]+")
        String carrierCode,
        @NotBlank @Size(max = 64) String carrierName,
        @NotBlank @Size(max = 64)
        @Pattern(regexp = "[A-Za-z0-9_-]+")
        String trackingNo,
        @NotNull @Min(0) @Max(2_147_483_646) Integer version) {
}
