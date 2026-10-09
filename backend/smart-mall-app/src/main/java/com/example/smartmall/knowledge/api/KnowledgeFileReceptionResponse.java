package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.application.KnowledgeFileReceptionResult;

public record KnowledgeFileReceptionResponse(
        String sourceId,
        String versionId,
        int versionNo,
        String fileId,
        String jobId,
        String jobNo,
        String status) {

    public static KnowledgeFileReceptionResponse from(KnowledgeFileReceptionResult result) {
        return new KnowledgeFileReceptionResponse(
                Long.toUnsignedString(result.sourceId()),
                Long.toUnsignedString(result.versionId()),
                result.versionNo(),
                Long.toUnsignedString(result.fileId()),
                Long.toUnsignedString(result.jobId()),
                result.jobNo(),
                result.status());
    }
}
