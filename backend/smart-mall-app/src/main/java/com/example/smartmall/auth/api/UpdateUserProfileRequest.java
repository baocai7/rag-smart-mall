package com.example.smartmall.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record UpdateUserProfileRequest(
        @NotBlank
        @Size(min = 1, max = 64)
        String nickname,
        @NotNull
        @PositiveOrZero
        Long version) {
}
