package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;

public record KnowledgeIndexJobRetryResult(
        long jobId,
        String status,
        LocalDateTime nextRetryAt) {
}
