package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryAttributeAdministrationService {

    private final CategoryAttributeRepository repository;

    public CategoryAttributeAdministrationService(CategoryAttributeRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ManagedCategoryAttribute> list(long categoryId) {
        if (!repository.existsActiveCategory(categoryId)) {
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "category not found.");
        }
        return repository.findManagedByCategory(categoryId);
    }
}
