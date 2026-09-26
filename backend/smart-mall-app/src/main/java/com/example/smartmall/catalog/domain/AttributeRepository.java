package com.example.smartmall.catalog.domain;

import java.util.List;
import java.util.Optional;

public interface AttributeRepository {

    List<ManagedAttribute> findAllManaged();

    Optional<ManagedAttribute> findManagedById(long id);

    boolean existsCode(String code);

    void insert(long id, String code, String name, String valueType, String unit, String optionJson);
}
