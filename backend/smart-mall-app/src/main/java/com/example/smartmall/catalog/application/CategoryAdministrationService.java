package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.CategoryRepository;
import com.example.smartmall.catalog.domain.ManagedCategory;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryAdministrationService {

    private final CategoryRepository repository;

    public CategoryAdministrationService(CategoryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ManagedCategory> list() {
        return repository.findAllManaged();
    }
}
