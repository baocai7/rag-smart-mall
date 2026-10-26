package com.example.smartmall.file.application;

import com.example.smartmall.file.domain.FileObjectWriteRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FileObjectLifecycleService {

    private final FileObjectWriteRepository repository;

    public FileObjectLifecycleService(FileObjectWriteRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void createUploading(
            long id,
            String bucket,
            String objectKey,
            String originalName,
            String contentType,
            long sizeBytes,
            byte[] sha256,
            long actorUserId) {
        repository.insertUploading(
                id, bucket, objectKey, originalName, contentType, sizeBytes, sha256, actorUserId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void createUploading(
            long id,
            String bucket,
            String objectKey,
            String originalName,
            String contentType,
            long sizeBytes,
            byte[] sha256,
            String bizType,
            long actorUserId) {
        repository.insertUploading(
                id, bucket, objectKey, originalName, contentType, sizeBytes, sha256, bizType,
                actorUserId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void activate(long id) {
        if (!repository.markActive(id)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "File upload state changed before activation.");
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(long id) {
        repository.markFailed(id);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void delete(long id) {
        if (!repository.markDeleted(id)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "File object state changed before deletion.");
        }
    }
}
