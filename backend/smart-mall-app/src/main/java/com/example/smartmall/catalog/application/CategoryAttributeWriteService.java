package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryAttributeWriteService {

    private final CategoryAttributeRepository repository;
    private final ProductAdministrationRepository administrationRepository;
    private final CurrentPrincipalProvider principals;

    public CategoryAttributeWriteService(CategoryAttributeRepository repository,
            ProductAdministrationRepository administrationRepository,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.administrationRepository = administrationRepository;
        this.principals = principals;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedCategoryAttribute create(CreateCategoryAttributeCommand command) {
        if (command.sortOrder() < 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "sortOrder must be at least 0.");
        }
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            if (!repository.existsActiveCategory(command.categoryId())) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Category was not found.");
            }
            if (!repository.existsAttribute(command.attributeId())) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Attribute was not found.");
            }
            if (repository.existsBinding(command.categoryId(), command.attributeId())) {
                recheck(actor);
                throw conflict();
            }
            try {
                repository.insertBinding(
                        command.categoryId(),
                        command.attributeId(),
                        command.required(),
                        command.sku(),
                        command.sortOrder());
            } catch (DuplicateKeyException exception) {
                recheck(actor);
                throw conflict();
            }
            var created = requireManaged(command.categoryId(), command.attributeId(), actor);
            recheck(actor);
            return created;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private ManagedCategoryAttribute requireManaged(long categoryId, long attributeId, long actor) {
        var found = repository.findManagedByCategoryAndAttribute(categoryId, attributeId).orElse(null);
        if (found == null) {
            recheck(actor);
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "Created category attribute binding could not be loaded.");
        }
        return found;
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

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Category attribute administration is currently unavailable.");
    }

    private ApiException conflict() {
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "Category attribute binding already exists.");
    }
}
