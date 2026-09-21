package com.example.smartmall.auth.api;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank
        @Size(min = 3, max = 20)
        @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "must contain only letters, digits, or underscores")
        String username,
        @NotBlank
        @Pattern(regexp = "^1\\d{10}$", message = "must be a valid 11-digit mobile number")
        String phone,
        @NotBlank
        @Size(min = 8, max = 64)
        String password,
        @AssertTrue(message = "must be accepted")
        boolean agree) {
}
