package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.CategoryIdGenerator;
import com.example.smartmall.catalog.domain.CategoryRecord;
import com.example.smartmall.catalog.domain.CategoryRepository;
import com.example.smartmall.catalog.domain.ManagedCategory;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryWriteService {

    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");
    private static final int MAX_DEPTH = 5;

    private final CategoryRepository repository;
    private final CategoryIdGenerator idGenerator;

    public CategoryWriteService(CategoryRepository repository, CategoryIdGenerator idGenerator) {
        this.repository = repository;
        this.idGenerator = idGenerator;
    }

    @Transactional
    public ManagedCategory create(CreateCategoryCommand command) {
        String code = normalizeCode(command.code());
        String name = normalizeName(command.name());
        long id = idGenerator.nextId();
        Long parentId = parseNullableId(command.parentId(), "parentId");
        CategoryRecord parent = parentId == null ? null : requireForUpdate(parentId);
        int level = parent == null ? 1 : parent.level() + 1;
        if (level > MAX_DEPTH) {
            throw business("Category depth cannot exceed 5.");
        }
        if (repository.existsCode(code, id)) {
            throw conflict("Category code already exists.");
        }
        String path = pathFor(parent);
        try {
            repository.insert(id, parentId, code, name, level, path,
                    command.sortOrder() == null ? 0 : command.sortOrder());
        } catch (DuplicateKeyException exception) {
            throw conflict("Category code already exists.");
        }
        return requireManaged(id);
    }

    @Transactional
    public ManagedCategory update(long id, UpdateCategoryCommand command) {
        CategoryRecord current = requireForUpdate(id);
        long expectedVersion = requireVersion(command.expectedVersion());
        if (command.name() == null && !command.parentSpecified() && command.sortOrder() == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "At least one category field must be provided.");
        }
        if (current.version() != expectedVersion) {
            throw conflict("Category was changed by another request.");
        }
        String name = command.name() == null ? current.name() : normalizeName(command.name());
        int sort = command.sortOrder() == null ? current.sortOrder() : command.sortOrder();
        Long parentId = current.parentId();
        boolean parentSpecified = command.parentSpecified();
        if (parentSpecified) {
            parentId = parseNullableId(command.parentId(), "parentId");
        }
        CategoryRecord parent = parentId == null ? null : requireForUpdate(parentId);
        if (parent != null && parent.id() == id) {
            throw business("Category cannot be its own parent.");
        }
        String currentDescendantPrefix = current.path() + Long.toUnsignedString(current.id()) + "/";
        if (parent != null && parent.path().startsWith(currentDescendantPrefix)) {
            throw business("Category cannot be moved below its own descendant.");
        }
        if ("ENABLED".equals(current.status()) && parent != null) {
            requireEnabledChain(parent);
        }
        int level = parent == null ? 1 : parent.level() + 1;
        if (level > MAX_DEPTH) {
            throw business("Category depth cannot exceed 5.");
        }
        String path = parentSpecified ? pathFor(parent) : current.path();
        List<CategoryRecord> subtree = parentSpecified && !path.equals(current.path())
                ? repository.findSubtreeForUpdate(currentDescendantPrefix)
                : List.of();
        validateSubtreeDepth(current, subtree, level);
        try {
            if (!repository.update(id, parentId, name, level, path, sort, expectedVersion)) {
                throw conflict("Category was changed by another request.");
            }
        } catch (DuplicateKeyException exception) {
            throw conflict("Category code already exists.");
        }
        if (!subtree.isEmpty()) {
            for (CategoryRecord descendant : subtree) {
                int descendantLevel = level + descendant.level() - current.level();
                String suffix = descendant.path().substring(currentDescendantPrefix.length());
                String newDescendantPrefix = path + Long.toUnsignedString(current.id()) + "/";
                repository.updateHierarchy(descendant.id(), descendantLevel, newDescendantPrefix + suffix);
            }
        }
        return requireManaged(id);
    }

    @Transactional
    public ManagedCategory updateStatus(long id, UpdateCategoryStatusCommand command) {
        CategoryRecord current = requireForUpdate(id);
        long expectedVersion = requireVersion(command.expectedVersion());
        if (current.version() != expectedVersion) {
            throw conflict("Category was changed by another request.");
        }
        if (command.enabled()) {
            requireEnabledAncestors(current);
            if (!repository.updateStatus(id, "ENABLED", expectedVersion)) {
                throw conflict("Category was changed by another request.");
            }
        } else {
            String descendantPrefix = current.path() + Long.toUnsignedString(current.id()) + "/";
            List<CategoryRecord> descendants = repository.findSubtreeForUpdate(descendantPrefix);
            if (descendants.stream().anyMatch(category -> "ENABLED".equals(category.status()))) {
                throw business("Disable enabled descendant categories first.");
            }
            if (!repository.updateStatus(id, "DISABLED", expectedVersion)) {
                throw conflict("Category was changed by another request.");
            }
        }
        return requireManaged(id);
    }

    @Transactional
    public void delete(long id, long expectedVersion) {
        CategoryRecord current = requireForUpdate(id);
        if (current.version() != expectedVersion) {
            throw conflict("Category was changed by another request.");
        }
        if ("ENABLED".equals(current.status())) {
            throw business("Disable the category before deleting it.");
        }
        if (repository.hasActiveChild(id)) {
            throw business("Category cannot be deleted while it has child categories.");
        }
        if (repository.hasActiveProduct(id)) {
            throw business("Category cannot be deleted while it has product references.");
        }
        if (!repository.softDelete(id, expectedVersion)) {
            throw conflict("Category was changed by another request.");
        }
    }

    private void validateSubtreeDepth(CategoryRecord current, List<CategoryRecord> subtree, int newLevel) {
        for (CategoryRecord descendant : subtree) {
            if (newLevel + descendant.level() - current.level() > MAX_DEPTH) {
                throw business("Category depth cannot exceed 5.");
            }
        }
    }

    private void requireEnabledAncestors(CategoryRecord category) {
        if (category.parentId() == null) {
            if (category.level() != 1 || !"/".equals(category.path())) {
                throw business("Category hierarchy is inconsistent.");
            }
            return;
        }
        CategoryRecord parent = requireForUpdate(category.parentId());
        if (category.level() != parent.level() + 1 || !category.path().equals(pathFor(parent))) {
            throw business("Category hierarchy is inconsistent.");
        }
        requireEnabledChain(parent);
    }

    private void requireEnabledChain(CategoryRecord category) {
        CategoryRecord current = category;
        int visited = 0;
        while (true) {
            if (!"ENABLED".equals(current.status())) {
                throw business("All category ancestors must be enabled first.");
            }
            if (current.parentId() == null) {
                if (current.level() != 1 || !"/".equals(current.path())) {
                    throw business("Category hierarchy is inconsistent.");
                }
                return;
            }
            if (++visited >= MAX_DEPTH) {
                throw business("Category hierarchy is inconsistent.");
            }
            CategoryRecord parent = requireForUpdate(current.parentId());
            if (current.level() != parent.level() + 1 || !current.path().equals(pathFor(parent))) {
                throw business("Category hierarchy is inconsistent.");
            }
            current = parent;
        }
    }

    private CategoryRecord requireForUpdate(long id) {
        return repository.findForUpdate(id)
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Category was not found."));
    }

    private ManagedCategory requireManaged(long id) {
        return repository.findManagedById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Category was not found."));
    }

    private String normalizeCode(String value) {
        String code = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(code).matches()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Category code must match [A-Z][A-Z0-9_]{0,63}.");
        }
        return code;
    }

    private String normalizeName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty() || name.length() > 128) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Category name must contain 1 to 128 characters.");
        }
        return name;
    }

    private Long parseNullableId(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            long id = Long.parseUnsignedLong(value.trim());
            if (id < 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, field + " must be an unsigned integer.");
        }
    }

    private String pathFor(CategoryRecord parent) {
        return parent == null ? "/"
                : parent.path() + Long.toUnsignedString(parent.id()) + "/";
    }

    private long requireVersion(Long version) {
        if (version == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "version is required.");
        }
        return version;
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    private ApiException business(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
