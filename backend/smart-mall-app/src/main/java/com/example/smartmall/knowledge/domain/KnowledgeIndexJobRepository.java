package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;
import java.util.List;

public interface KnowledgeIndexJobRepository {

    boolean mayManage(long actor);

    void auditRetry(long actor, String trace, long jobId, int retryCount, LocalDateTime nextRetryAt);

    KnowledgeIndexJobPage findPage(KnowledgeIndexJobQuery query);

    KnowledgeIndexJobSummary findDetail(long jobId);

    List<KnowledgeIndexJobClaim> claimBatch(String workerId, int limit,
            LocalDateTime now, LocalDateTime leaseUntil);

    boolean heartbeat(long jobId, String workerId, LocalDateTime now, LocalDateTime leaseUntil);

    boolean advanceStage(long jobId, String workerId, KnowledgeIndexStage expectedStage,
            KnowledgeIndexStage nextStage, int progressPercent, LocalDateTime now);

    KnowledgeIndexJobRetryState findRetryState(long jobId);

    boolean scheduleRetry(long jobId, int expectedRetryCount, LocalDateTime nextRetryAt);
}
