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

    boolean markActive(long id);

    boolean markFailed(long id);
}
