package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;

/** A worker-owned lease over one knowledge indexing job. */
public record KnowledgeIndexJobClaim(
        long id,
        String jobNo,
        long versionId,
        KnowledgeIndexStage stage,
        int retryCount,
        LocalDateTime leaseUntil) {
}
