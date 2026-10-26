package com.example.smartmall.file.application;

import com.example.smartmall.file.domain.FailedProductMediaRepository;
import com.example.smartmall.file.domain.ObjectStorage;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Explicit one-file internal recovery; invocation requires an independently authorized caller. */
@Service
public class FailedProductMediaRecoveryService {
    private static final Duration QUIET_PERIOD=Duration.ofMinutes(5);
    private static final Pattern KEY=Pattern.compile("product-media/[0-9]{4}/(?:0[1-9]|1[0-2])/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(?:png|jpg|jpeg|webp|pdf|mp4)");
    private final FailedProductMediaRepository repository;
    private final ObjectStorage storage;
    private final MinioProperties properties;
    private final Clock clock;

    public FailedProductMediaRecoveryService(FailedProductMediaRepository repository,ObjectStorage storage,
            MinioProperties properties,Clock clock) {
        this.repository=repository;this.storage=storage;this.properties=properties;this.clock=clock;
    }

    @Transactional(timeout=10)
    public Result recover(long fileId,long expectedCreatorId,String expectedObjectKey) {
        if(fileId<=0||expectedCreatorId<=0||expectedObjectKey==null||!KEY.matcher(expectedObjectKey).matches())throw conflict();
        if(!properties.enabled())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"File storage is temporarily unavailable.");
        var file=repository.lock(fileId,expectedCreatorId,properties.bucket())
                .orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"File was not found."));
        if(file.id()!=fileId||file.creatorId()!=expectedCreatorId||!Objects.equals(file.bucket(),properties.bucket())
                ||!Objects.equals(file.objectKey(),expectedObjectKey))throw conflict();
        if("DELETED".equals(file.status())&&file.deleted())return Result.ALREADY_MARKED_DELETED;
        if(!"FAILED".equals(file.status())||file.deleted()||file.createdAt()==null
                ||file.createdAt().isAfter(clock.instant().minus(QUIET_PERIOD)))throw conflict();
        if(repository.hasReferences(fileId,expectedObjectKey))throw conflict();
        // Keep the row lock across the bounded storage call; FAILED stays retryable on either failure.
        storage.delete(file.bucket(),file.objectKey());
        if(!repository.markDeleted(file))throw conflict();
        return Result.DELETED;
    }
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"File is not eligible for failed media recovery.");}
    public enum Result {DELETED,ALREADY_MARKED_DELETED}
}
