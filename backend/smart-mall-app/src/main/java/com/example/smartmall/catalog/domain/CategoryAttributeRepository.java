package com.example.smartmall.catalog.domain;

import java.util.List;
import java.util.Optional;

public interface CategoryAttributeRepository {

    boolean existsActiveCategory(long categoryId);

    boolean existsAttribute(long attributeId);

    boolean existsBinding(long categoryId, long attributeId);

    List<ManagedCategoryAttribute> findManagedByCategory(long categoryId);

    Optional<ManagedCategoryAttribute> findManagedByCategoryAndAttribute(
            long categoryId, long attributeId);

    void insertBinding(long categoryId, long attributeId,
            boolean required, boolean sku, int sortOrder);
}
