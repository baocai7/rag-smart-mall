package com.example.smartmall.faq.api;

import com.example.smartmall.faq.domain.FaqVersionSummary;
import java.time.LocalDateTime;

public record FaqVersionResponse(
        String id,
        int versionNo,
        String question,
        String answer,
        String status,
        String knowledgeVersionId,
        String knowledgeVersionStatus,
        String indexJobId,
        String indexJobNo,
        String indexJobStatus,
        LocalDateTime effectiveFrom,
        LocalDateTime effectiveTo,
        String createdBy,
        String approvedBy,
        LocalDateTime approvedAt,
        LocalDateTime createdAt) {

    static FaqVersionResponse from(FaqVersionSummary value) {
        return new FaqVersionResponse(Long.toUnsignedString(value.id()), value.versionNo(),
                value.question(), value.answer(), value.status(),
                unsigned(value.knowledgeVersionId()), value.knowledgeVersionStatus(),
                unsigned(value.indexJobId()), value.indexJobNo(), value.indexJobStatus(),
                value.effectiveFrom(), value.effectiveTo(), Long.toUnsignedString(value.createdBy()),
                unsigned(value.approvedBy()), value.approvedAt(), value.createdAt());
    }

    private static String unsigned(Long value) {
        return value == null ? null : Long.toUnsignedString(value);
    }
}
