package com.example.smartmall.file.domain;

/** State and reference guard for one server-created knowledge upload. */
public interface KnowledgeUploadFileRepository {
    State find(long fileId, boolean lock);
    boolean hasReferences(long fileId, String objectKey);
    boolean markActive(long fileId);
    boolean markFailed(long fileId);
    record State(long id,long creatorId,String bucket,String key,String originalName,String contentType,
                 long sizeBytes,byte[] sha256,String status,String bizType,boolean deleted) {}
}
