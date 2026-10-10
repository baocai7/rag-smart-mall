package com.example.smartmall.knowledge.api;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateKnowledgeSourceRequest(
        @NotBlank String sourceType,
        @NotBlank @Size(max = 255) String title,
        JsonNode description,
        @NotNull @Min(0) Integer version) {

    public String descriptionValue() {
        if (description == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "description is required; use null to clear it.");
        }
        if (description.isNull()) {
            return null;
        }
        if (!description.isTextual()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "description must be a string or null.");
        }
        return description.textValue();
    }
}
