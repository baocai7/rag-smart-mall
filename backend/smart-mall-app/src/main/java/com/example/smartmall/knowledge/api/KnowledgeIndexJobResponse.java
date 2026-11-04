package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
import java.time.LocalDateTime;

public record KnowledgeIndexJobResponse(
        String id,
        String jobNo,
        String versionId,
        String stage,
        String status,
        int progressPercent,
        int retryCount,
        int maxRetry,
        String errorCode,
        String errorMessage,
        LocalDateTime startedAt,
        LocalDateTime finishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {


    public static KnowledgeIndexJobResponse from(KnowledgeIndexJobSummary job) {
        var failure = KnowledgeFailureSummary.fromStoredCode(job.errorCode());
        return new KnowledgeIndexJobResponse(
                Long.toUnsignedString(job.id()),
                job.jobNo(),
                Long.toUnsignedString(job.versionId()),
                job.stage(),
                job.status(),
                job.progressPercent(),
                job.retryCount(),
                job.maxRetry(),
                failure.code(),
                failure.message(),
                job.startedAt(),
                job.finishedAt(),
                job.createdAt(),
                job.updatedAt());
    }
}
