package com.example.smartmall.ai.domain;

import java.time.LocalDateTime;

public record PromptVersion(long id, long templateId, String templateCode, int versionNo,
        String content, String contentHash, String variablesSchema, String status,
        long createdBy, Long approvedBy, LocalDateTime createdAt, LocalDateTime activatedAt) { }
