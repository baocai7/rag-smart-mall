package com.example.smartmall.file.infrastructure.storage;

import com.example.smartmall.file.domain.PrivateObjectPresence;
import com.example.smartmall.shared.error.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix="smart-mall.infrastructure.minio",name="enabled",havingValue="false",matchIfMissing=true)
public class UnavailablePrivateObjectPresence implements PrivateObjectPresence {
    @Override public boolean exists(String bucket,String key){throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Private upload observation is currently unavailable.");}
}
