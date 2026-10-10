package com.example.smartmall.knowledge.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateKnowledgeSourceRequest(
        @NotBlank @Size(max = 64) String sourceCode,
        String productId,
        @NotBlank String sourceType,
        @NotBlank @Size(max = 255) String title,
        @Size(max = 1000) String description) {
}
