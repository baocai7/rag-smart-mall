package com.example.smartmall.catalog.application;

import java.util.List;

public record CreateAttributeCommand(
        String code,
        String name,
        String valueType,
        String unit,
        List<String> options,
        long actorUserId) {
}
