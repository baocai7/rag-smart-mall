package com.example.smartmall.catalog.domain;

import java.util.List;

public interface CategoryAttributeRepository {

    boolean existsActiveCategory(long categoryId);

    List<ManagedCategoryAttribute> findManagedByCategory(long categoryId);
}
