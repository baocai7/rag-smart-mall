package com.example.smartmall.admin.domain;

import java.time.LocalDateTime;

public record AuditLogEntry(
        long id,
        String traceId,
        Long actorUserId,
        String actorRoleCode,
        String actionCode,
        String targetType,
        String targetId,
        String resultCode,
        String beforeJson,
        String afterJson,
        LocalDateTime createdAt) {
}
