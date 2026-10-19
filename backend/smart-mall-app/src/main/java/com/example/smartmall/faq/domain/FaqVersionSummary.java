package com.example.smartmall.faq.domain;

import java.time.LocalDateTime;

public record FaqVersionSummary(
        long id,
        int versionNo,
        String question,
        String answer,
        String status,
        Long knowledgeVersionId,
        String knowledgeVersionStatus,
        Long indexJobId,
        String indexJobNo,
        String indexJobStatus,
        LocalDateTime effectiveFrom,
        LocalDateTime effectiveTo,
        long createdBy,
        Long approvedBy,
        LocalDateTime approvedAt,
        LocalDateTime createdAt) {
}
