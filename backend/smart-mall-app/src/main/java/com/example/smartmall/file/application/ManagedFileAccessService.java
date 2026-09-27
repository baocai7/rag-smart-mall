package com.example.smartmall.file.application;

import com.example.smartmall.file.domain.FileObjectRepository;
import com.example.smartmall.file.domain.ObjectUrlSigner;
import com.example.smartmall.file.domain.PublicFileObject;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.net.URI;
import java.time.Duration;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ManagedFileAccessService {

    private static final Duration URL_VALIDITY = Duration.ofMinutes(5);

    private final FileObjectRepository repository;
    private final ObjectUrlSigner urlSigner;

    public ManagedFileAccessService(FileObjectRepository repository, ObjectUrlSigner urlSigner) {
        this.repository = repository;
        this.urlSigner = urlSigner;
    }

    @Transactional(readOnly = true)
    public URI createProductMediaUrl(long fileId) {
        PublicFileObject file = repository.findManagedProductMedia(fileId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "File was not found."));
        return urlSigner.signGet(file.bucket(), file.objectKey(), URL_VALIDITY);
    }
}
