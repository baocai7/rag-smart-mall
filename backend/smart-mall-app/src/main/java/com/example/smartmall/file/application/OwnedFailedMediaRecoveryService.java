package com.example.smartmall.file.application;

import com.example.smartmall.file.domain.FailedProductMediaRepository;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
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
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    public FailedProductMediaRecoveryService.Result recover(long fileId,boolean confirmed){
        if(fileId<=0||!confirmed)throw new ApiException(ErrorCode.VALIDATION_FAILED,"Positive fileId and explicit confirmation are required.");
        long actor=actor();
        String key=repository.findOwnedKey(fileId,actor,properties.bucket()).orElse(null);
        if(key==null){
            recheck(actor);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"File was not found.");
        }
        var result=recovery.recover(fileId,actor,key);
        recheck(actor);
        return result;
    }
    private long actor(){
        long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        try {
            if(!repository.canManageCatalog(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Catalog permission is required.");
            return actor;
        } catch (TransactionException exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Catalog authorization is temporarily unavailable.");
        }
    }
    private void recheck(long actor){if(actor()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Catalog permission is required.");}
}
