package com.example.smartmall.knowledge.domain;

public record KnowledgeIndexJobQuery(
        Long versionId,
        String status,
        String stage,
        int page,
        int size) {
}
