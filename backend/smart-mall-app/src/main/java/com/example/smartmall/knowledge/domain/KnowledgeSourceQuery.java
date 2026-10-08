package com.example.smartmall.knowledge.domain;

public record KnowledgeSourceQuery(
        Long productId,
        String status,
        int page,
        int size) {
}
