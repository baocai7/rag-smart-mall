package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.domain.CategoryTreeNode;
import java.util.List;

public record CategoryResponse(
        String id,
        String code,
        String name,
        int level,
        List<CategoryResponse> children) {

    public CategoryResponse {
        children = List.copyOf(children);
    }

    public static CategoryResponse from(CategoryTreeNode category) {
        return new CategoryResponse(
                Long.toUnsignedString(category.id()),
                category.code(),
                category.name(),
                category.level(),
                category.children().stream().map(CategoryResponse::from).toList());
    }
}
