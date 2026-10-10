package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;

public interface KnowledgeIndexJobRepository {

    KnowledgeIndexJobPage findPage(KnowledgeIndexJobQuery query);

    KnowledgeIndexJobRetryState findRetryState(long jobId);

    boolean scheduleRetry(long jobId, int expectedRetryCount, LocalDateTime nextRetryAt);
}
