package com.example.smartmall.file.infrastructure.storage;

import jakarta.validation.constraints.AssertTrue;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "smart-mall.infrastructure.minio")
public record MinioProperties(
        boolean enabled,
        String endpoint,
        String accessKey,
        String secretKey,
        String bucket) {

    @AssertTrue(message = "endpoint, access-key, secret-key and bucket are required when MinIO is enabled")
    public boolean isConfigurationComplete() {
        return !enabled
                || isNotBlank(endpoint)
                && isNotBlank(accessKey)
                && isNotBlank(secretKey)
                && isNotBlank(bucket);
    }

    private static boolean isNotBlank(String value) {
        return value != null && !value.isBlank();
    }
}
