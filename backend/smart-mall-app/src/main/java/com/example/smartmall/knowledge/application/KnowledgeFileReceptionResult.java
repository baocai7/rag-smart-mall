package com.example.smartmall.knowledge.application;

public record KnowledgeFileReceptionResult(
        long sourceId,
        long versionId,
        int versionNo,
        long fileId,
        long jobId,
        String jobNo,
        String status) {
}
