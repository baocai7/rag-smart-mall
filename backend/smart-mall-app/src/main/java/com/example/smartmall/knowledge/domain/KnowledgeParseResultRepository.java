package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;

public interface KnowledgeParseResultRepository {

    boolean markParsing(long jobId, long versionId, String workerId, LocalDateTime now);

    boolean recordSuccess(long jobId, long versionId, String workerId, String parserVersion,
            int pageCount, int charCount, LocalDateTime now);

    boolean recordNeedsReview(long jobId, long versionId, String workerId, String errorCode,
            String errorMessage, String parserVersion, int pageCount, int charCount,
            LocalDateTime now);

    boolean recordFailure(long jobId, long versionId, String workerId, String errorCode,
            String errorMessage, LocalDateTime now);
}
