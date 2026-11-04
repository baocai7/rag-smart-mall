package com.example.smartmall.file.infrastructure.storage;

import com.example.smartmall.file.domain.PrivateObjectPresence;
import com.example.smartmall.shared.error.*;
import io.minio.MinioClient;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix="smart-mall.infrastructure.minio",name="enabled",havingValue="true")
public class MinioPrivateObjectPresence implements PrivateObjectPresence {
    private final MinioClient client;
    public MinioPrivateObjectPresence(MinioClient client){this.client=client;}
    @Override public boolean exists(String bucket,String key){
        try{client.statObject(StatObjectArgs.builder().bucket(bucket).object(key).build());return true;}
        catch(ErrorResponseException exception){
            if("NoSuchKey".equals(exception.errorResponse().code()))return false;
            throw unavailable();
        }catch(Exception exception){throw unavailable();}
    }
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Private upload observation is currently unavailable.");}
}
