package com.example.smartmall.file.infrastructure.storage;

import jakarta.validation.constraints.AssertTrue;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "smart-mall.infrastructure.minio")
public record MinioProperties(
        boolean enabled,
        String endpoint,
        String accessKey,
        String secretKey,
        String bucket,
        Duration connectTimeout,
        Duration writeTimeout,
        Duration readTimeout) {

    @ConstructorBinding
    public MinioProperties {
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(2) : connectTimeout;
        writeTimeout = writeTimeout == null ? Duration.ofSeconds(5) : writeTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(5) : readTimeout;
        if (connectTimeout.toMillis() < 1 || writeTimeout.toMillis() < 1 || readTimeout.toMillis() < 1) {
            throw new IllegalArgumentException("MinIO timeouts must be at least one millisecond.");
        }
    }

    public MinioProperties(boolean enabled, String endpoint, String accessKey, String secretKey, String bucket) {
        this(enabled, endpoint, accessKey, secretKey, bucket, null, null, null);
    }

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
