package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryAttributeWriteService {

    private final CategoryAttributeRepository repository;

    public CategoryAttributeWriteService(CategoryAttributeRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public ManagedCategoryAttribute create(CreateCategoryAttributeCommand command) {
        if (!repository.existsActiveCategory(command.categoryId())) {
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Category was not found.");
        }
        if (!repository.existsAttribute(command.attributeId())) {
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Attribute was not found.");
        }
        if (repository.existsBinding(command.categoryId(), command.attributeId())) {
            throw conflict();
        }
        try {
            repository.insertBinding(
                    command.categoryId(),
                    command.attributeId(),
                    command.required(),
                    command.sku(),
                    command.sortOrder());
        } catch (DuplicateKeyException exception) {
            throw conflict();
        }
        return repository.findManagedByCategoryAndAttribute(
                        command.categoryId(), command.attributeId())
                .orElseThrow(() -> new ApiException(
                        ErrorCode.INTERNAL_ERROR, "Created category attribute binding could not be loaded."));
    }

    private ApiException conflict() {
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "Category attribute binding already exists.");
    }
}
