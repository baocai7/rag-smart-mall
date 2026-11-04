package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryAttributeAdministrationService {

    private final CategoryAttributeRepository repository;
    private final ProductAdministrationRepository administrationRepository;
    private final CurrentPrincipalProvider principals;

    public CategoryAttributeAdministrationService(CategoryAttributeRepository repository,
            ProductAdministrationRepository administrationRepository,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.administrationRepository = administrationRepository;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public List<ManagedCategoryAttribute> list(long categoryId) {
        try {
            long actor = authorize();
            if (!repository.existsActiveCategory(categoryId)) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "category not found.");
            }
            var result = repository.findManagedByCategory(categoryId);
            recheck(actor);
            return result;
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
        if (!administrationRepository.mayManage(actor)) {
            throw denied();
        }
        return actor;
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Category attribute administration is currently unavailable.");
    }
}
