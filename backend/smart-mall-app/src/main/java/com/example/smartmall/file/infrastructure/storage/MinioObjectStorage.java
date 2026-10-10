package com.example.smartmall.file.infrastructure.storage;

import com.example.smartmall.file.domain.ObjectStorage;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import io.minio.MinioClient;
import io.minio.GetObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.UploadObjectArgs;
import java.io.InputStream;
import java.nio.file.Path;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "smart-mall.infrastructure.minio", name = "enabled", havingValue = "true")
public class MinioObjectStorage implements ObjectStorage {

    private final MinioClient client;

    public MinioObjectStorage(MinioClient client) {
        this.client = client;
    }

    @Override
    public void put(String bucket, String objectKey, Path source, String contentType) {
        try {
            client.uploadObject(UploadObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .filename(source.toString())
                    .contentType(contentType)
                    .build());
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    @Override
    public InputStream get(String bucket, String objectKey) {
        try {
            return client.getObject(GetObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    @Override
    public void delete(String bucket, String objectKey) {
        try {
            client.removeObject(RemoveObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
        } catch (Exception exception) {
            throw unavailable();
        }
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "File storage is temporarily unavailable.");
    }
}
