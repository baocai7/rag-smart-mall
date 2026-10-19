package com.example.smartmall.faq.domain;

import java.time.LocalDateTime;

public record FaqSummary(
        long id,
        String faqCode,
        Long productId,
        String title,
        String status,
        int version,
        Integer activeVersionNo,
        Integer latestVersionNo,
        String latestVersionStatus,
        LocalDateTime updatedAt) {
}
