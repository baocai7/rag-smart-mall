package com.example.smartmall.shared.pagination;

import java.util.List;

public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public PageResponse {
        items = items == null ? List.of() : List.copyOf(items);
        if (page < 0 || size < 1 || totalElements < 0 || totalPages < 0) {
            throw new IllegalArgumentException("Page metadata must be non-negative and size must be positive.");
        }
    }
}
