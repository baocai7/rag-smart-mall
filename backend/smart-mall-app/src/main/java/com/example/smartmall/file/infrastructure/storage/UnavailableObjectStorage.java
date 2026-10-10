package com.example.smartmall.file.infrastructure.storage;

import com.example.smartmall.file.domain.ObjectStorage;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.io.InputStream;
import java.nio.file.Path;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "smart-mall.infrastructure.minio",
        name = "enabled",
        havingValue = "false",
        matchIfMissing = true)
public class UnavailableObjectStorage implements ObjectStorage {

    @Override
    public void put(String bucket, String objectKey, Path source, String contentType) {
        throw unavailable();
    }

    @Override
    public InputStream get(String bucket, String objectKey) {
        throw unavailable();
    }

    @Override
    public void delete(String bucket, String objectKey) {
        throw unavailable();
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "File storage is temporarily unavailable.");
    }
}
