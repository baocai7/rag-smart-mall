package com.example.smartmall.search.domain;

import java.time.LocalDateTime;

public interface ProductIndexJobRepository {

    ProductIndexJobPage findPage(ProductIndexJobQuery query);

    ProductIndexJobSummary findDetail(long jobId);

    ProductIndexJobRetryState findRetryState(long jobId);

    boolean scheduleRetry(long jobId, int expectedRetryCount, LocalDateTime nextRetryAt);
}
