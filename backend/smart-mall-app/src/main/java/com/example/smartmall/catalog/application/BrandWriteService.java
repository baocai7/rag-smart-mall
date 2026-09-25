package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.BrandIdGenerator;
import com.example.smartmall.catalog.domain.BrandRecord;
import com.example.smartmall.catalog.domain.BrandRepository;
import com.example.smartmall.catalog.domain.ManagedBrand;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BrandWriteService {

    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");

    private final BrandRepository repository;
    private final BrandIdGenerator idGenerator;

    public BrandWriteService(BrandRepository repository, BrandIdGenerator idGenerator) {
        this.repository = repository;
        this.idGenerator = idGenerator;
    }

    @Transactional
    public ManagedBrand create(CreateBrandCommand command) {
        String code = normalizeCode(command.code());
        String name = normalizeName(command.name());
        String description = normalizeDescription(command.description());
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();
        long id = idGenerator.nextId();
        if (repository.existsCode(code, id)) {
            throw conflict("Brand code already exists.");
        }
        try {
            repository.insert(id, code, name, description, sortOrder);
        } catch (DuplicateKeyException exception) {
            throw conflict("Brand code already exists.");
        }
        return requireManaged(id);
    }

    @Transactional
    public ManagedBrand update(long id, UpdateBrandCommand command) {
        BrandRecord current = repository.findForUpdate(id)
                .orElseThrow(() -> notFound());
        long expectedVersion = requireVersion(command.expectedVersion());
        if (command.name() == null && !command.descriptionSpecified()
                && command.sortOrder() == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "At least one brand field must be provided.");
        }
        if (current.version() != expectedVersion) {
            throw conflict("Brand was changed by another request.");
        }
        String name = command.name() == null ? current.name() : normalizeName(command.name());
        String description = command.descriptionSpecified()
                ? normalizeDescription(command.description()) : current.description();
        int sortOrder = command.sortOrder() == null ? current.sortOrder() : command.sortOrder();
        if (!repository.update(id, name, description, sortOrder, expectedVersion)) {
            throw conflict("Brand was changed by another request.");
        }
        return requireManaged(id);
    }

    private ManagedBrand requireManaged(long id) {
        return repository.findManagedById(id).orElseThrow(this::notFound);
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

    private ApiException notFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Brand was not found.");
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
