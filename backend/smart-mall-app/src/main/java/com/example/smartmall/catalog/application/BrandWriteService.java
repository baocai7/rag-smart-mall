package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.BrandIdGenerator;
import com.example.smartmall.catalog.domain.BrandRecord;
import com.example.smartmall.catalog.domain.BrandRepository;
import com.example.smartmall.catalog.domain.ManagedBrand;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BrandWriteService {

    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");

    private final BrandRepository repository;
    private final BrandIdGenerator idGenerator;
    private final ProductAdministrationRepository administrationRepository;
    private final CurrentPrincipalProvider principals;

    public BrandWriteService(BrandRepository repository, BrandIdGenerator idGenerator,
            ProductAdministrationRepository administrationRepository, CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.administrationRepository = administrationRepository;
        this.principals = principals;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedBrand create(CreateBrandCommand command) {
        String code = normalizeCode(command.code());
        String name = normalizeName(command.name());
        String description = normalizeDescription(command.description());
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            long id = idGenerator.nextId();
            if (repository.existsCode(code, id)) {
                recheck(actor);
                throw conflict("Brand code already exists.");
            }
            try {
                repository.insert(id, code, name, description, sortOrder);
            } catch (DuplicateKeyException exception) {
                throw conflict("Brand code already exists.");
            }
            var created = requireManaged(id, actor);
            recheck(actor);
            return created;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedBrand update(long id, UpdateBrandCommand command) {
        long expectedVersion = requireVersion(command.expectedVersion());
        if (command.name() == null && !command.descriptionSpecified()
                && command.sortOrder() == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "At least one brand field must be provided.");
        }
        String parsedName = command.name() == null ? null : normalizeName(command.name());
        String parsedDescription = command.descriptionSpecified()
                ? normalizeDescription(command.description()) : null;
        Integer parsedSort = command.sortOrder();
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            BrandRecord current = repository.findForUpdate(id).orElse(null);
            if (current == null) {
                recheck(actor);
                throw notFound();
            }
            if (current.version() != expectedVersion) {
                throw conflict("Brand was changed by another request.");
            }
            String name = parsedName == null ? current.name() : parsedName;
            String description = command.descriptionSpecified() ? parsedDescription : current.description();
            int sortOrder = parsedSort == null ? current.sortOrder() : parsedSort;
            if (!repository.update(id, name, description, sortOrder, expectedVersion)) {
                throw conflict("Brand was changed by another request.");
            }
            var updated = requireManaged(id, actor);
            recheck(actor);
            return updated;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedBrand updateStatus(long id, UpdateBrandStatusCommand command) {
        long expectedVersion = requireVersion(command.expectedVersion());
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            BrandRecord current = repository.findForUpdate(id).orElse(null);
            if (current == null) {
                recheck(actor);
                throw notFound();
            }
            if (current.version() != expectedVersion) {
                throw conflict("Brand was changed by another request.");
            }
            if (!command.enabled() && repository.hasOnSaleProduct(id)) {
                recheck(actor);
                throw business("Take all on-sale products off sale before disabling the brand.");
            }
            String status = command.enabled() ? "ENABLED" : "DISABLED";
            if (!repository.updateStatus(id, status, expectedVersion)) {
                throw conflict("Brand was changed by another request.");
            }
            var updated = requireManaged(id, actor);
            recheck(actor);
            return updated;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public void delete(long id, long expectedVersion, long actorUserId) {
        if (expectedVersion < 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "version must be greater than or equal to 0.");
        }
        try {
            long actor = authorize();
            if (actor != actorUserId) {
                throw denied();
            }
            BrandRecord current = repository.findForUpdate(id).orElse(null);
            if (current == null) {
                recheck(actor);
                throw notFound();
            }
            if (current.version() != expectedVersion) {
                throw conflict("Brand was changed by another request.");
            }
            if ("ENABLED".equals(current.status())) {
                recheck(actor);
                throw business("Disable the brand before deleting it.");
            }
            if (repository.hasProductReference(id)) {
                recheck(actor);
                throw business("Brand cannot be deleted while it has product references.");
            }
            if (!repository.softDelete(id, expectedVersion)) {
                throw conflict("Brand was changed by another request.");
            }
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private ManagedBrand requireManaged(long id, long actor) {
        var found = repository.findManagedById(id).orElse(null);
        if (found == null) {
            recheck(actor);
            throw notFound();
        }
        return found;
    }

    private String normalizeCode(String value) {
        String code = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(code).matches()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Brand code must match [A-Z][A-Z0-9_]{0,63}.");
        }
        return code;
    }

    private String normalizeName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty() || name.length() > 128) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Brand name must contain 1 to 128 characters.");
        }
        return name;
    }

    private String normalizeDescription(String value) {
        if (value == null) {
            return null;
        }
        String description = value.trim();
        if (description.length() > 1000) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Brand description must not exceed 1000 characters.");
        }
        return description.isEmpty() ? null : description;
    }

    private long requireVersion(Long version) {
        if (version == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "version is required.");
        }
        return version;
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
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
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Brand administration is currently unavailable.");
    }

    private ApiException notFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Brand was not found.");
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    private ApiException business(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
