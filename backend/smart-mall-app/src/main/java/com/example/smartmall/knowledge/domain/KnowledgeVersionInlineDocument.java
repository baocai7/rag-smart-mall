package com.example.smartmall.knowledge.domain;

public record KnowledgeVersionInlineDocument(
        long versionId,
        String title,
        String content,
        byte[] contentHash) {
}
