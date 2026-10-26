package com.example.smartmall.file.application;

import com.example.smartmall.file.domain.FileObjectIdGenerator;
import com.example.smartmall.file.domain.ObjectStorage;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import java.io.InputStream;
import java.nio.file.Path;
import org.springframework.stereotype.Service;

@Service
public class FileObjectStorageService {

    private final FileObjectIdGenerator idGenerator;
    private final FileObjectLifecycleService lifecycle;
    private final ObjectStorage storage;
    private final MinioProperties properties;

    public FileObjectStorageService(
            FileObjectIdGenerator idGenerator,
            FileObjectLifecycleService lifecycle,
            ObjectStorage storage,
            MinioProperties properties) {
        this.idGenerator = idGenerator;
        this.lifecycle = lifecycle;
        this.storage = storage;
        this.properties = properties;
    }

    public long nextId() {
        return idGenerator.nextId();
    }

    public String bucket() {
        return properties.bucket();
    }

    public void createUploading(long id, String objectKey, String originalName,
            String contentType, long sizeBytes, byte[] sha256, String bizType, long actorUserId) {
        lifecycle.createUploading(id, properties.bucket(), objectKey, originalName,
                contentType, sizeBytes, sha256, bizType, actorUserId);
    }

    public void put(String objectKey, Path source, String contentType) {
        storage.put(properties.bucket(), objectKey, source, contentType);
    }

    public InputStream get(String objectKey) {
        return storage.get(properties.bucket(), objectKey);
    }

    public void activate(long id) {
        lifecycle.activate(id);
    }

    public void fail(long id) {
        lifecycle.fail(id);
    }

    public void delete(String objectKey) {
        storage.delete(properties.bucket(), objectKey);
    }

    public void deleteMetadata(long id) {
        lifecycle.delete(id);
    }
}
