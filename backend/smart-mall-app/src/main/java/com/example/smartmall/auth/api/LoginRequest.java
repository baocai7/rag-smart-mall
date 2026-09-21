package com.example.smartmall.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank
        @Size(max = 64)
        String account,
        @NotBlank
        @Size(max = 64)
        String password) {
}
