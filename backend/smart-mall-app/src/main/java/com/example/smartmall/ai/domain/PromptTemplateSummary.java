package com.example.smartmall.ai.domain;

public record PromptTemplateSummary(long id, String templateCode, String name,
        String purpose, String status, Integer activeVersionNo, long createdBy) { }
