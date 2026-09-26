package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.BrandRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BrandDirectoryService {

    private final BrandRepository repository;

    public BrandDirectoryService(BrandRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<String> listAvailableNames() {
        return repository.findPublicNames().stream().distinct().toList();
    }
}
