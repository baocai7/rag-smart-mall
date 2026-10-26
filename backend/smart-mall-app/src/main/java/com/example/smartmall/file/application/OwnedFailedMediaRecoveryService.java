package com.example.smartmall.file.application;

import com.example.smartmall.file.domain.FailedProductMediaRepository;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OwnedFailedMediaRecoveryService {
    private final CurrentPrincipalProvider principals;
    private final FailedProductMediaRepository repository;
    private final FailedProductMediaRecoveryService recovery;
    private final MinioProperties properties;
    public OwnedFailedMediaRecoveryService(CurrentPrincipalProvider principals,FailedProductMediaRepository repository,
            FailedProductMediaRecoveryService recovery,MinioProperties properties){
        this.principals=principals;this.repository=repository;this.recovery=recovery;this.properties=properties;
    }
    @Transactional(timeout=10,isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public FailedProductMediaRecoveryService.Result recover(long fileId,boolean confirmed){
        if(fileId<=0||!confirmed)throw new ApiException(ErrorCode.VALIDATION_FAILED,"Positive fileId and explicit confirmation are required.");
        long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        if(!repository.canManageCatalog(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Catalog permission is required.");
        String key=repository.findOwnedKey(fileId,actor,properties.bucket()).orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"File was not found."));
        return recovery.recover(fileId,actor,key);
    }
}
