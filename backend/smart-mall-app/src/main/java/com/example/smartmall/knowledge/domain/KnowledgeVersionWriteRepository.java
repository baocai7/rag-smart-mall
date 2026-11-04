package com.example.smartmall.knowledge.domain;

public interface KnowledgeVersionWriteRepository {

    SourceState findSource(long sourceId, boolean lock);

    boolean registered(long versionId,long sourceId,long fileId,long jobId,long actorId,byte[] hash,String trace);

    void auditReceived(long actorId,String role,String trace,long sourceId,long versionId,int versionNo,long fileId,long jobId,byte[] hash,long sizeBytes);

    record SourceState(long id,String status,int version) {}

    boolean sourceAvailable(long sourceId);

    boolean contentHashExists(long sourceId, byte[] contentHash);

    int receivedVersionNo(long versionId);

    int nextVersionNo(long sourceId);

    void insert(long id, long sourceId, int versionNo, long fileId, byte[] contentHash);
}
