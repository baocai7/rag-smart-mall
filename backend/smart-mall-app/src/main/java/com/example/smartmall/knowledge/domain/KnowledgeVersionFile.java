package com.example.smartmall.knowledge.domain;

public record KnowledgeVersionFile(
        long versionId,
        String bucket,
        String objectKey,
        String originalName,
        long sizeBytes,
        byte[] sha256) {
}
