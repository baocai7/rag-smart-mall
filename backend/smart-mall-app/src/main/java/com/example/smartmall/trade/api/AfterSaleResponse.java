package com.example.smartmall.trade.api;

import com.example.smartmall.trade.domain.AfterSaleRecord;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record AfterSaleResponse(
        String id,
        String afterSaleNo,
        String orderId,
        String userId,
        String type,
        String status,
        String reason,
        String description,
        BigDecimal requestedAmount,
        BigDecimal approvedAmount,
        String reviewedBy,
        Instant reviewedAt,
        String resultText,
        Instant createdAt,
        Instant updatedAt,
        List<ItemResponse> items,
        List<String> attachmentFileIds,
        List<EventResponse> events
) {
    public record ItemResponse(
            String orderItemId,
            int quantity,
            BigDecimal amount
    ) {}

    public record EventResponse(
            String id,
            String fromStatus,
            String toStatus,
            String note,
            Instant createdAt
    ) {}

    public static AfterSaleResponse from(AfterSaleRecord record) {
        List<ItemResponse> itemResponses = record.items().stream()
                .map(it -> new ItemResponse(
                        Long.toUnsignedString(it.orderItemId()),
                        it.quantity(),
                        it.amount()
                ))
                .toList();

        List<String> attachmentResponses = record.attachmentFileIds().stream()
                .map(Long::toUnsignedString)
                .toList();

        List<EventResponse> eventResponses = record.events().stream()
                .map(ev -> new EventResponse(
                        Long.toUnsignedString(ev.id()),
                        ev.fromStatus() == null ? null : ev.fromStatus().name(),
                        ev.toStatus().name(),
                        ev.note(),
                        ev.createdAt()
                ))
                .toList();

        return new AfterSaleResponse(
                Long.toUnsignedString(record.id()),
                record.afterSaleNo(),
                Long.toUnsignedString(record.orderId()),
                Long.toUnsignedString(record.userId()),
                record.type().name(),
                record.status().name(),
                record.reason(),
                record.description(),
                record.requestedAmount(),
                record.approvedAmount(),
                record.reviewedBy() == null ? null : Long.toUnsignedString(record.reviewedBy()),
                record.reviewedAt(),
                record.resultText(),
                record.createdAt(),
                record.updatedAt(),
                itemResponses,
                attachmentResponses,
                eventResponses
        );
    }
}
