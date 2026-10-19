package com.example.smartmall.faq.api;

import com.example.smartmall.faq.domain.FaqSummary;
import java.time.LocalDateTime;

public record FaqResponse(
        String id,
        String faqCode,
        String productId,
        String title,
        String status,
        int version,
        Integer activeVersionNo,
        Integer latestVersionNo,
        String latestVersionStatus,
        LocalDateTime updatedAt) {

    static FaqResponse from(FaqSummary value) {
        return new FaqResponse(Long.toUnsignedString(value.id()), value.faqCode(),
                value.productId() == null ? null : Long.toUnsignedString(value.productId()),
                value.title(), value.status(), value.version(), value.activeVersionNo(),
                value.latestVersionNo(), value.latestVersionStatus(), value.updatedAt());
    }
}
