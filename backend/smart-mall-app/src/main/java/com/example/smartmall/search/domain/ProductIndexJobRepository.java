package com.example.smartmall.search.domain;

import java.time.LocalDateTime;

public interface ProductIndexJobRepository {

    boolean mayManage(long actor);

    ProductIndexJobPage findPage(ProductIndexJobQuery query);

    ProductIndexJobSummary findDetail(long jobId);

    ProductIndexJobRetryState findRetryState(long jobId);

    boolean scheduleRetry(long jobId, int expectedRetryCount, LocalDateTime nextRetryAt);

    void auditRetry(long actor, String trace, long jobId, int retryCount, LocalDateTime nextRetryAt);
}
