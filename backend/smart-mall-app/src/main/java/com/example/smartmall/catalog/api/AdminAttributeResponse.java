package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.domain.ManagedAttribute;
import com.fasterxml.jackson.annotation.JsonRawValue;

public record AdminAttributeResponse(
        String id,
        String code,
        String name,
        String valueType,
        String unit,
        @JsonRawValue String optionJson,
        boolean enabled) {

    public static AdminAttributeResponse from(ManagedAttribute attribute) {
        return new AdminAttributeResponse(
                Long.toUnsignedString(attribute.id()),
                attribute.code(),
                attribute.name(),
                attribute.valueType(),
                attribute.unit(),
                attribute.optionJson(),
                attribute.enabled());
    }
}
