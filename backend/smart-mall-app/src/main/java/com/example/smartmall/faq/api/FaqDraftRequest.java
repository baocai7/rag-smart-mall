package com.example.smartmall.faq.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record FaqDraftRequest(
        @NotNull @Min(0) Integer expectedFaqVersion,
        @NotBlank @Size(max = 1000) String question,
        @NotBlank @Size(max = 60000) String answer,
        LocalDateTime effectiveFrom,
        LocalDateTime effectiveTo) {
}
