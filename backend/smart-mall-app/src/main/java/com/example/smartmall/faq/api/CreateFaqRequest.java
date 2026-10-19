package com.example.smartmall.faq.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record CreateFaqRequest(
        String productId,
        @NotBlank @Size(max = 255) String title,
        @NotBlank @Size(max = 1000) String question,
        @NotBlank @Size(max = 60000) String answer,
        LocalDateTime effectiveFrom,
        LocalDateTime effectiveTo) {
}
