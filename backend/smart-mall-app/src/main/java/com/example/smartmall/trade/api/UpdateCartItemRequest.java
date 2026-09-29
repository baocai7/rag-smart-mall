package com.example.smartmall.trade.api;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record UpdateCartItemRequest(
        @Min(1) @Max(99) Integer quantity,
        Boolean selected) {

    @AssertTrue(message = "At least one of quantity or selected must be provided.")
    public boolean isUpdateRequested() {
        return quantity != null || selected != null;
    }
}
