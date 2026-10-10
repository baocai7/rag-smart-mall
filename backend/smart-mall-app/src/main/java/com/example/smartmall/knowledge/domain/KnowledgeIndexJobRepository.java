package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;

public interface KnowledgeIndexJobRepository {

    KnowledgeIndexJobPage findPage(KnowledgeIndexJobQuery query);

    KnowledgeIndexJobSummary findDetail(long jobId);

    boolean advanceStage(long jobId, KnowledgeIndexStage expectedStage,
            KnowledgeIndexStage nextStage, int progressPercent);

    KnowledgeIndexJobRetryState findRetryState(long jobId);

    boolean scheduleRetry(long jobId, int expectedRetryCount, LocalDateTime nextRetryAt);
}
