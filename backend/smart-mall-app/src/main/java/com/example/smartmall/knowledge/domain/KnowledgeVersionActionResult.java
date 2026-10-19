package com.example.smartmall.knowledge.domain;

public record KnowledgeVersionActionResult(long versionId, long sourceId, String status,
        int sourceVersion, Long replacedVersionId) { }
