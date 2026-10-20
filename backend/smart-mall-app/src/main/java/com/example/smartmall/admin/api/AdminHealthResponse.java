package com.example.smartmall.admin.api;

import java.time.OffsetDateTime;
import java.util.Map;

public record AdminHealthResponse(
        String status,
        Map<String, ComponentStatus> components,
        Map<String, ModelStatus> models,
        OffsetDateTime checkedAt) {

    public record ComponentStatus(String status) {
    }

    public record ModelStatus(String status, String modelName, Integer dimensions) {
    }
}
