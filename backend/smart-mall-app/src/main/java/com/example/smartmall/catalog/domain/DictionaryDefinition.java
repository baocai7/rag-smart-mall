package com.example.smartmall.catalog.domain;

import java.util.List;

public record DictionaryDefinition(
        String typeCode,
        String typeName,
        String description,
        List<DictionaryItem> items) {

    public DictionaryDefinition {
        items = List.copyOf(items);
    }

    public record DictionaryItem(String code, String name, int sortOrder) {
    }
}
