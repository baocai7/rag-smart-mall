package com.example.smartmall.catalog.domain;

import java.util.Optional;

public interface DictionaryRepository {

    Optional<DictionaryDefinition> findEnabledByTypeCode(String typeCode);
}
