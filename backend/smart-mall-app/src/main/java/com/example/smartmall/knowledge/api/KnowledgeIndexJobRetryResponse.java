package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryResult;
import java.time.LocalDateTime;

public record KnowledgeIndexJobRetryResponse(
        String jobId,
        String status,
        LocalDateTime nextRetryAt) {

    public static KnowledgeIndexJobRetryResponse from(KnowledgeIndexJobRetryResult result) {
        return new KnowledgeIndexJobRetryResponse(
                Long.toUnsignedString(result.jobId()), result.status(), result.nextRetryAt());
    }
}
