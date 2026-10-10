package com.example.smartmall.knowledge.api;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateKnowledgeSourceProductRequest(
        JsonNode productId,
        @NotNull @Min(0) Integer version) {

    public String productIdValue() {
        if (productId == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "productId is required.");
        }
        if (productId.isNull()) {
            return null;
        }
        if (!productId.isTextual()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "productId must be a decimal string or null.");
        }
        return productId.textValue();
    }
}
