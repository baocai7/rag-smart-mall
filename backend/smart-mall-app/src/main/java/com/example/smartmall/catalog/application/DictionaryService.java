package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.DictionaryCache;
import com.example.smartmall.catalog.domain.DictionaryDefinition;
import com.example.smartmall.catalog.domain.DictionaryRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DictionaryService {

    private static final String NOT_FOUND_MESSAGE = "Dictionary type was not found.";

    private final DictionaryRepository repository;
    private final DictionaryCache cache;

    public DictionaryService(DictionaryRepository repository, DictionaryCache cache) {
        this.repository = repository;
        this.cache = cache;
    }

    @Transactional(readOnly = true)
    public DictionaryDefinition get(String rawTypeCode) {
        String typeCode = normalize(rawTypeCode);
        return cache.find(typeCode).orElseGet(() -> loadAndCache(typeCode));
    }

    private DictionaryDefinition loadAndCache(String typeCode) {
        DictionaryDefinition dictionary = repository.findEnabledByTypeCode(typeCode)
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE));
        cache.put(dictionary);
        return dictionary;
    }

    private String normalize(String typeCode) {
        return typeCode.trim().toUpperCase(Locale.ROOT);
    }
}
