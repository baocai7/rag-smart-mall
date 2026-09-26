package com.example.smartmall.file.infrastructure.storage;

import com.example.smartmall.file.domain.ObjectUrlSigner;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.http.Method;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "smart-mall.infrastructure.minio", name = "enabled", havingValue = "true")
public class MinioObjectUrlSigner implements ObjectUrlSigner {

    private final MinioClient client;

    public MinioObjectUrlSigner(MinioClient client) {
        this.client = client;
    }

    @Override
    public URI signGet(String bucket, String objectKey, Duration validity) {
        try {
            String url = client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucket)
                    .object(objectKey)
                    .expiry(Math.toIntExact(validity.toSeconds()), TimeUnit.SECONDS)
                    .build());
            return URI.create(url);
        } catch (Exception exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "File storage is temporarily unavailable.");
        }
    }
}
