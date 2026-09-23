package com.example.smartmall.catalog.domain;

import java.util.Optional;

public interface DictionaryCache {

    Optional<DictionaryDefinition> find(String typeCode);

    void put(DictionaryDefinition dictionary);

    void invalidate(String typeCode);
}
