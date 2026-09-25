package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.BrandRepository;
import com.example.smartmall.catalog.domain.ManagedBrand;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BrandAdministrationService {

    private final BrandRepository repository;

    public BrandAdministrationService(BrandRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ManagedBrand> list() {
        return repository.findAllManaged();
    }
}
