package com.example.smartmall.file.domain;

public interface FileObjectWriteRepository {

    void insertUploading(
            long id,
            String bucket,
            String objectKey,
            String originalName,
            String contentType,
            long sizeBytes,
            byte[] sha256,
            long actorUserId);

    default void insertUploading(
            long id,
            String bucket,
            String objectKey,
            String originalName,
            String contentType,
            long sizeBytes,
            byte[] sha256,
            String bizType,
            long actorUserId) {
        insertUploading(id, bucket, objectKey, originalName, contentType, sizeBytes, sha256,
                actorUserId);
    }

    boolean markActive(long id);

    boolean markFailed(long id);

    boolean markDeleted(long id);
}
