package com.example.smartmall.admin.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AlertEvent(long id, String alertCode, String severity, String component,
        String status, BigDecimal metricValue, BigDecimal thresholdValue, String traceId,
        String summary, Long acknowledgedBy, LocalDateTime acknowledgedAt,
        LocalDateTime closedAt, LocalDateTime createdAt) {}
