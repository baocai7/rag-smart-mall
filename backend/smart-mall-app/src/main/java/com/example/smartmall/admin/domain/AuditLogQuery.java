package com.example.smartmall.admin.domain;

import java.time.LocalDateTime;

public record AuditLogQuery(
        Long actorUserId,
        String actionCode,
        String targetType,
        String targetId,
        String resultCode,
        String traceId,
        LocalDateTime from,
        LocalDateTime to,
        LocalDateTime cursorCreatedAt,
        Long cursorId,
        int limit) {
}
