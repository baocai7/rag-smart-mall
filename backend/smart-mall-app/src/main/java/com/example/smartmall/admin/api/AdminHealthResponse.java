package com.example.smartmall.admin.api;

import java.time.OffsetDateTime;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record AdminHealthResponse(
        String status,
        Map<String, ComponentStatus> components,
        Map<String, ModelStatus> models,
        List<QueueStatus> queues,
        List<FailedTask> failedTasks,
        OffsetDateTime checkedAt) {

    public record ComponentStatus(String status) {
    }

    public record ModelStatus(String status, String modelName, Integer dimensions) {
    }

    public record QueueStatus(String name, long pending, long failed) {
    }

    public record FailedTask(
            String id,
            String type,
            String target,
            String error,
            int retries,
            LocalDateTime failedAt) {
    }
}
