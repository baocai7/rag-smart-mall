package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.AttributeIdGenerator;
import com.example.smartmall.catalog.domain.AttributeRepository;
import com.example.smartmall.catalog.domain.ManagedAttribute;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AttributeWriteService {

    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");
    private static final Set<String> VALUE_TYPES = Set.of("TEXT", "NUMBER", "BOOLEAN", "OPTION");

    private final AttributeRepository repository;
    private final AttributeIdGenerator idGenerator;
    private final ObjectMapper objectMapper;

    public AttributeWriteService(AttributeRepository repository,
            AttributeIdGenerator idGenerator,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ManagedAttribute create(CreateAttributeCommand command) {
        String code = normalizeCode(command.code());
        String name = normalizeName(command.name());
        String valueType = normalizeValueType(command.valueType());
        String unit = normalizeUnit(command.unit());
        String optionJson = normalizeOptions(valueType, command.options());
        long id = idGenerator.nextId();
        if (repository.existsCode(code)) {
            throw conflict("Attribute code already exists.");
        }
        try {
            repository.insert(id, code, name, valueType, unit, optionJson);
        } catch (DuplicateKeyException exception) {
            throw conflict("Attribute code already exists.");
        }
        return repository.findManagedById(id)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.INTERNAL_ERROR, "Created attribute could not be loaded."));
    }

    private String normalizeCode(String value) {
        String code = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(code).matches()) {
            throw validation("Attribute code must match [A-Z][A-Z0-9_]{0,63}.");
        }
        return code;
    }

    private String normalizeName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty() || name.length() > 128) {
            throw validation("Attribute name must contain 1 to 128 characters.");
        }
        return name;
    }

    private String normalizeValueType(String value) {
        String valueType = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!VALUE_TYPES.contains(valueType)) {
            throw validation("Attribute valueType must be TEXT, NUMBER, BOOLEAN, or OPTION.");
        }
        return valueType;
    }

    private String normalizeUnit(String value) {
        if (value == null) {
            return null;
        }
        String unit = value.trim();
        if (unit.length() > 32) {
            throw validation("Attribute unit must not exceed 32 characters.");
        }
        return unit.isEmpty() ? null : unit;
    }

    private String normalizeOptions(String valueType, List<String> values) {
        List<String> options = values == null ? List.of() : values;
        if (!"OPTION".equals(valueType)) {
            if (!options.isEmpty()) {
                throw validation("Only OPTION attributes may provide options.");
            }
            return null;
        }
        if (options.isEmpty()) {
            throw validation("OPTION attributes must provide at least one option.");
        }
        List<String> normalized = new ArrayList<>(options.size());
        Set<String> unique = new HashSet<>();
        for (String value : options) {
            String option = value == null ? "" : value.trim();
            if (option.isEmpty() || option.length() > 64) {
                throw validation("Each attribute option must contain 1 to 64 characters.");
            }
            if (!unique.add(option)) {
                throw validation("Attribute options must be unique after trimming.");
            }
            normalized.add(option);
        }
        try {
            return objectMapper.writeValueAsString(normalized);
        } catch (JsonProcessingException exception) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Attribute options could not be encoded.");
        }
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
