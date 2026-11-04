package com.example.smartmall.file.application;

import com.example.smartmall.file.domain.FailedProductMediaRepository;
import com.example.smartmall.file.domain.FileObjectRepository;
import com.example.smartmall.file.domain.ObjectUrlSigner;
import com.example.smartmall.file.domain.PublicFileObject;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.net.URI;
import java.time.Duration;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ManagedFileAccessService {

    private static final Duration URL_VALIDITY = Duration.ofMinutes(5);

    private final FileObjectRepository repository;
    private final ObjectUrlSigner urlSigner;
    private final FailedProductMediaRepository catalogAuthority;
    private final CurrentPrincipalProvider principals;

    public ManagedFileAccessService(FileObjectRepository repository, ObjectUrlSigner urlSigner,
            FailedProductMediaRepository catalogAuthority, CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.urlSigner = urlSigner;
        this.catalogAuthority = catalogAuthority;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public URI createProductMediaUrl(long fileId) {
        try {
            long actor = authorize();
            PublicFileObject file = repository.findManagedProductMedia(fileId).orElse(null);
            if (file == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "File was not found.");
            }
            recheck(actor);
            return urlSigner.signGet(file.bucket(), file.objectKey(), URL_VALIDITY);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        if (!catalogAuthority.canManageCatalog(actor)) {
            throw denied();
        }
        return actor;
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Product media administration is currently unavailable.");
    }
}
