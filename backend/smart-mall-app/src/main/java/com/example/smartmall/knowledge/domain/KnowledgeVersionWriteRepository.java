package com.example.smartmall.knowledge.domain;

public interface KnowledgeVersionWriteRepository {

    boolean sourceAvailable(long sourceId);

    boolean contentHashExists(long sourceId, byte[] contentHash);

    int nextVersionNo(long sourceId);

    void insert(long id, long sourceId, int versionNo, long fileId, byte[] contentHash);
}
