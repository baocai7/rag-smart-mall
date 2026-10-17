package com.example.smartmall.rag.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateRagFeedbackRequest(
        @NotBlank @Pattern(regexp = "[0-9A-HJKMNP-TV-Z]{26}") String messageId,
        @Min(-1) int rating,
        @Size(max = 32) String reason,
        @Size(max = 1_000) String comment) {
}
