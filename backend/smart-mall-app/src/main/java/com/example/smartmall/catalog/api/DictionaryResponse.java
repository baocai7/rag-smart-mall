package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.domain.DictionaryDefinition;
import java.util.List;

public record DictionaryResponse(
        String typeCode,
        String typeName,
        String description,
        List<DictionaryItemResponse> items) {

    public DictionaryResponse {
        items = List.copyOf(items);
    }

    public static DictionaryResponse from(DictionaryDefinition dictionary) {
        return new DictionaryResponse(
                dictionary.typeCode(),
                dictionary.typeName(),
                dictionary.description(),
                dictionary.items().stream().map(DictionaryItemResponse::from).toList());
    }

    public record DictionaryItemResponse(String code, String name, int sortOrder) {

        private static DictionaryItemResponse from(DictionaryDefinition.DictionaryItem item) {
            return new DictionaryItemResponse(item.code(), item.name(), item.sortOrder());
        }
    }
}
