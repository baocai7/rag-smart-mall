package com.example.smartmall.rag.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Validated input for the POST SSE assistant boundary. */
public record ChatStreamRequest(
        @NotBlank @Pattern(regexp = "[0-9A-HJKMNP-TV-Z]{26}") String sessionId,
        @NotBlank @Size(max = 4_000) String message,
        @Pattern(regexp = "[1-9][0-9]{0,19}") String productId,
        @Size(max = 2_000) String constraints) {
}
