package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.domain.KnowledgeVersionActionResult;

public record KnowledgeVersionActionResponse(String versionId, String sourceId, String status,
        int sourceVersion, String replacedVersionId) {
    public static KnowledgeVersionActionResponse from(KnowledgeVersionActionResult result) {
        return new KnowledgeVersionActionResponse(Long.toUnsignedString(result.versionId()),
                Long.toUnsignedString(result.sourceId()), result.status(), result.sourceVersion(),
                result.replacedVersionId() == null ? null : Long.toUnsignedString(result.replacedVersionId()));
    }
}
