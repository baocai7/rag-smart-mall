package com.example.smartmall.knowledge.domain;

public interface KnowledgeIndexJobWriteRepository {

    long insert(long id, String jobNo, byte[] idempotencyKey, long versionId, long requestedBy);
}
