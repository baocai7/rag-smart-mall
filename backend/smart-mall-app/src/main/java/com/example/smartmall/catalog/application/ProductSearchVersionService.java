package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.ProductSearchVersionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Catalog owns its projection version. Callers must join the job confirmation transaction. */
@Service
public class ProductSearchVersionService {
    private final ProductSearchVersionRepository repository;

    public ProductSearchVersionService(ProductSearchVersionRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean acknowledge(long productId, long appliedVersion) {
        if (productId <= 0 || appliedVersion < 0 || appliedVersion == Long.MAX_VALUE) {
            throw new IllegalArgumentException("Product projection identity or version is invalid.");
        }
        return repository.acknowledge(productId, appliedVersion);
    }
}
