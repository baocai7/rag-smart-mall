package com.example.smartmall.catalog.domain;

import java.util.List;

public interface CategoryRepository {

    List<CategoryDefinition> findEnabled();

    List<ManagedCategory> findAllManaged();
}
