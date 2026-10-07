package com.example.smartmall.fulfillment.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record AppendShipmentEventRequest(
        @NotBlank
        @Pattern(regexp = "PICKED|SHIPPED|TRANSIT|DELIVERED|EXCEPTION")
        String eventType,
        @NotNull Instant eventTime,
        @Size(max = 255) String location,
        @NotBlank @Size(max = 500) String description,
        @NotNull Boolean visibleToUser) {
}
