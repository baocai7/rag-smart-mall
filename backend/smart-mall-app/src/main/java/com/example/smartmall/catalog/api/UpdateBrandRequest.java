package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.UpdateBrandCommand;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UpdateBrandRequest(
        @Size(max = 128) String name,
        JsonNode description,
        @Min(0) Integer sort,
        @Min(0) Long version) {

    public UpdateBrandCommand toCommand() {
        boolean descriptionSpecified = description != null;
        String descriptionValue = null;
        if (descriptionSpecified && !description.isNull()) {
            if (!description.isTextual()) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "description must be a string or null.");
            }
            descriptionValue = description.textValue();
        }
        return new UpdateBrandCommand(
                name, descriptionSpecified, descriptionValue, sort, version, 0);
    }
}
