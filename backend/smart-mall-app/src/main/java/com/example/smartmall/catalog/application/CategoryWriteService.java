package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.CategoryIdGenerator;
import com.example.smartmall.catalog.domain.CategoryRecord;
import com.example.smartmall.catalog.domain.CategoryRepository;
import com.example.smartmall.catalog.domain.ManagedCategory;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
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
public class CategoryWriteService {

    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");
    private static final int MAX_DEPTH = 5;

    private final CategoryRepository repository;
    private final CategoryIdGenerator idGenerator;
    private final ProductAdministrationRepository administrationRepository;
    private final CurrentPrincipalProvider principals;

    public CategoryWriteService(CategoryRepository repository, CategoryIdGenerator idGenerator,
            ProductAdministrationRepository administrationRepository, CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.administrationRepository = administrationRepository;
        this.principals = principals;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedCategory create(CreateCategoryCommand command) {
        String code = normalizeCode(command.code());
        String name = normalizeName(command.name());
        Long parentId = parseNullableId(command.parentId(), "parentId");
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            CategoryRecord parent = null;
            if (parentId != null) {
                parent = repository.findForUpdate(parentId).orElse(null);
                if (parent == null) {
                    recheck(actor);
                    throw notFound();
                }
            }
            int level = parent == null ? 1 : parent.level() + 1;
            if (level > MAX_DEPTH) {
                throw business("Category depth cannot exceed 5.");
            }
            long id = idGenerator.nextId();
            if (repository.existsCode(code, id)) {
                recheck(actor);
                throw conflict("Category code already exists.");
            }
            String path = pathFor(parent);
            try {
                repository.insert(id, parentId, code, name, level, path, sortOrder);
            } catch (DuplicateKeyException exception) {
                throw conflict("Category code already exists.");
            }
            var created = requireManaged(id, actor);
            recheck(actor);
            return created;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedCategory update(long id, UpdateCategoryCommand command) {
        long expectedVersion = requireVersion(command.expectedVersion());
        if (command.name() == null && !command.parentSpecified() && command.sortOrder() == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "At least one category field must be provided.");
        }
        String parsedName = command.name() == null ? null : normalizeName(command.name());
        Long parsedParent = command.parentSpecified()
                ? parseNullableId(command.parentId(), "parentId") : null;
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            CategoryRecord current = repository.findForUpdate(id).orElse(null);
            if (current == null) {
                recheck(actor);
                throw notFound();
            }
            if (current.version() != expectedVersion) {
                throw conflict("Category was changed by another request.");
            }
            String name = parsedName == null ? current.name() : parsedName;
            int sort = command.sortOrder() == null ? current.sortOrder() : command.sortOrder();
            Long parentId = command.parentSpecified() ? parsedParent : current.parentId();
            CategoryRecord parent = null;
            if (parentId != null) {
                parent = repository.findForUpdate(parentId).orElse(null);
                if (parent == null) {
                    recheck(actor);
                    throw notFound();
                }
            }
            if (parent != null && parent.id() == id) {
                throw business("Category cannot be its own parent.");
            }
            String currentDescendantPrefix = current.path() + Long.toUnsignedString(current.id()) + "/";
            if (parent != null && parent.path().startsWith(currentDescendantPrefix)) {
                throw business("Category cannot be moved below its own descendant.");
            }
            if ("ENABLED".equals(current.status()) && parent != null) {
                requireEnabledChain(parent, actor);
            }
            int level = parent == null ? 1 : parent.level() + 1;
            if (level > MAX_DEPTH) {
                throw business("Category depth cannot exceed 5.");
            }
            String path = command.parentSpecified() ? pathFor(parent) : current.path();
            List<CategoryRecord> subtree = command.parentSpecified() && !path.equals(current.path())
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
            var updated = requireManaged(id, actor);
            recheck(actor);
            return updated;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedCategory updateStatus(long id, UpdateCategoryStatusCommand command) {
        long expectedVersion = requireVersion(command.expectedVersion());
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            CategoryRecord current = repository.findForUpdate(id).orElse(null);
            if (current == null) {
                recheck(actor);
                throw notFound();
            }
            if (current.version() != expectedVersion) {
                throw conflict("Category was changed by another request.");
            }
            if (command.enabled()) {
                requireEnabledAncestors(current, actor);
                if (!repository.updateStatus(id, "ENABLED", expectedVersion)) {
                    throw conflict("Category was changed by another request.");
                }
            } else {
                String descendantPrefix = current.path() + Long.toUnsignedString(current.id()) + "/";
                List<CategoryRecord> descendants = repository.findSubtreeForUpdate(descendantPrefix);
                if (descendants.stream().anyMatch(category -> "ENABLED".equals(category.status()))) {
                    recheck(actor);
                    throw business("Disable enabled descendant categories first.");
                }
                if (!repository.updateStatus(id, "DISABLED", expectedVersion)) {
                    throw conflict("Category was changed by another request.");
                }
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
            CategoryRecord current = repository.findForUpdate(id).orElse(null);
            if (current == null) {
                recheck(actor);
                throw notFound();
            }
            if (current.version() != expectedVersion) {
                throw conflict("Category was changed by another request.");
            }
            if ("ENABLED".equals(current.status())) {
                recheck(actor);
                throw business("Disable the category before deleting it.");
            }
            if (repository.hasActiveChild(id)) {
                recheck(actor);
                throw business("Category cannot be deleted while it has child categories.");
            }
            if (repository.hasActiveProduct(id)) {
                recheck(actor);
                throw business("Category cannot be deleted while it has product references.");
            }
            if (!repository.softDelete(id, expectedVersion)) {
                throw conflict("Category was changed by another request.");
            }
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private void validateSubtreeDepth(CategoryRecord current, List<CategoryRecord> subtree, int newLevel) {
        for (CategoryRecord descendant : subtree) {
            if (newLevel + descendant.level() - current.level() > MAX_DEPTH) {
                throw business("Category depth cannot exceed 5.");
            }
        }
    }

    private void requireEnabledAncestors(CategoryRecord category, long actor) {
        if (category.parentId() == null) {
            if (category.level() != 1 || !"/".equals(category.path())) {
                throw business("Category hierarchy is inconsistent.");
            }
            return;
        }
        CategoryRecord parent = requireForUpdate(category.parentId(), actor);
        if (category.level() != parent.level() + 1 || !category.path().equals(pathFor(parent))) {
            throw business("Category hierarchy is inconsistent.");
        }
        requireEnabledChain(parent, actor);
    }

    private void requireEnabledChain(CategoryRecord category, long actor) {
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
            CategoryRecord parent = requireForUpdate(current.parentId(), actor);
            if (current.level() != parent.level() + 1 || !current.path().equals(pathFor(parent))) {
                throw business("Category hierarchy is inconsistent.");
            }
            current = parent;
        }
    }

    private CategoryRecord requireForUpdate(long id, long actor) {
        var found = repository.findForUpdate(id).orElse(null);
        if (found == null) {
            recheck(actor);
            throw notFound();
        }
        return found;
    }

    private ManagedCategory requireManaged(long id, long actor) {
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
                "Category administration is currently unavailable.");
    }

    private ApiException notFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Category was not found.");
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    private ApiException business(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
