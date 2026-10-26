package com.example.smartmall.admin.domain;

import java.time.LocalDateTime;

public record AuditExportRequest(long id, String jobNo, String status, int progressPercent,
        Long requestedBy, Long resultFileId, LocalDateTime createdAt, LocalDateTime finishedAt) {
}
