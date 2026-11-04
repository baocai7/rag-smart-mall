package com.example.smartmall.trade.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record AfterSaleRecord(
        long id,
        String afterSaleNo,
        long orderId,
        long userId,
        AfterSaleType type,
        AfterSaleStatus status,
        String reason,
        String description,
        BigDecimal requestedAmount,
        BigDecimal approvedAmount,
        Long reviewedBy,
        Instant reviewedAt,
        String resultText,
        int version,
        Instant createdAt,
        Instant updatedAt,
        List<AfterSaleItemRecord> items,
        List<Long> attachmentFileIds,
        List<AfterSaleEventRecord> events
) {
    public record AfterSaleItemRecord(
            long afterSaleId,
            long orderItemId,
            int quantity,
            BigDecimal amount
    ) {}

    public record AfterSaleEventRecord(
            long id,
            long afterSaleId,
            AfterSaleStatus fromStatus,
            AfterSaleStatus toStatus,
            Long actorUserId,
            String note,
            String traceId,
            Instant createdAt
    ) {}
}
