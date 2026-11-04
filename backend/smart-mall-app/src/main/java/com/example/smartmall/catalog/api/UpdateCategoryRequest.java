package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.UpdateCategoryCommand;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UpdateCategoryRequest(
        @Size(max = 128) String name,
        JsonNode parentId,
        @Min(0) Integer sort,
        @Min(0) Long version) {

    public UpdateCategoryCommand toCommand() {
        boolean parentSpecified = parentId != null;
        String parentValue = null;
        if (parentSpecified && !parentId.isNull()) {
            if (!parentId.isTextual()) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "parentId must be a string or null.");
            }
            parentValue = parentId.textValue();
        }
        return new UpdateCategoryCommand(name, parentSpecified, parentValue, sort, version, 0);
    }
}
