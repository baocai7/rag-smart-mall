package com.example.smartmall.trade.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ApplyAfterSaleRequest(
        @NotBlank String type,
        @NotBlank @Size(max = 255) String reason,
        @Size(max = 2000) String description,
        @NotEmpty List<ItemRequest> items,
        List<String> fileIds
) {
    public record ItemRequest(
            @NotNull String orderItemId,
            int quantity
    ) {}
}
