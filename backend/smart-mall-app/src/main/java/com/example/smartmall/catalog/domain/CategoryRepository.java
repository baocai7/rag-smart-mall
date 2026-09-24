package com.example.smartmall.catalog.domain;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository {

    List<CategoryDefinition> findEnabled();

    List<ManagedCategory> findAllManaged();

    Optional<CategoryRecord> findForUpdate(long id);

    Optional<ManagedCategory> findManagedById(long id);

    boolean existsCode(String code, long excludedId);

    void insert(long id, Long parentId, String code, String name, int level, String path, int sortOrder);

    boolean update(long id, Long parentId, String name, int level, String path,
            int sortOrder, long expectedVersion);

    boolean updateStatus(long id, String status, long expectedVersion);

    boolean softDelete(long id, long expectedVersion);

    boolean hasActiveChild(long parentId);

    boolean hasActiveProduct(long categoryId);

    List<CategoryRecord> findSubtreeForUpdate(String pathPrefix);

    void updateHierarchy(long id, int level, String path);
}
