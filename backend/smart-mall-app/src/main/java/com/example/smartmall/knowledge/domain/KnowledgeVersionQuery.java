package com.example.smartmall.knowledge.domain;

public record KnowledgeVersionQuery(
        long sourceId,
        String status,
        int page,
        int size) {
}
