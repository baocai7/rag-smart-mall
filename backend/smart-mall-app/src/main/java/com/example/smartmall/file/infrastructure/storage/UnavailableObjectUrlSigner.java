package com.example.smartmall.file.infrastructure.storage;

import com.example.smartmall.file.domain.ObjectUrlSigner;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "smart-mall.infrastructure.minio",
        name = "enabled",
        havingValue = "false",
        matchIfMissing = true)
public class UnavailableObjectUrlSigner implements ObjectUrlSigner {

    @Override
    public URI signGet(String bucket, String objectKey, Duration validity) {
        throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "File storage is temporarily unavailable.");
    }
}
