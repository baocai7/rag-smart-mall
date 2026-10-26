package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;

/** Lease-fenced database writes for verified chunks and job terminal states. */
public interface KnowledgeIndexJobResultRepository {
    boolean lockOwnedVerification(long jobId, long versionId, long sourceId, String workerId, LocalDateTime now);

    boolean succeed(long jobId, long versionId, String workerId, int indexVersion, LocalDateTime now);

    boolean fail(long jobId, long versionId, String workerId, String errorCode, String message, LocalDateTime now);

    boolean scheduleDependencyRetry(long jobId, long versionId, String workerId, int expectedRetryCount,
            String errorCode, String message, LocalDateTime now, LocalDateTime nextRetryAt);
}
