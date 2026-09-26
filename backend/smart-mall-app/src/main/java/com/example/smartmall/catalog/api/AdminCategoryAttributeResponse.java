package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
import com.fasterxml.jackson.annotation.JsonRawValue;

public record AdminCategoryAttributeResponse(
        String attributeId,
        String code,
        String name,
        String valueType,
        String unit,
        @JsonRawValue String optionJson,
        boolean required,
        boolean sku,
        int sortOrder) {

    public static AdminCategoryAttributeResponse from(ManagedCategoryAttribute attribute) {
        return new AdminCategoryAttributeResponse(
                Long.toUnsignedString(attribute.attributeId()),
                attribute.code(),
                attribute.name(),
                attribute.valueType(),
                attribute.unit(),
                attribute.optionJson(),
                attribute.required(),
                attribute.sku(),
                attribute.sortOrder());
    }
}
