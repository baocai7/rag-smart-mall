package com.example.smartmall.knowledge.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpdateKnowledgeSourceStatusRequest(
        @NotBlank String status,
        @NotNull @Min(0) Integer version) {
}
