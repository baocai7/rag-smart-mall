package com.example.smartmall.rag.api;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateRagSessionRequest(
        @Pattern(regexp = "[1-9]\\d{0,19}", message = "must be a positive product id")
        String productId,
        @Size(max = 255, message = "must not exceed 255 characters")
        String title) {
}
