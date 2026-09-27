package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.PublicProductDetail;
import com.example.smartmall.catalog.domain.PublicProductRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicProductService {

    private final PublicProductRepository repository;

    public PublicProductService(PublicProductRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PublicProductDetail getDetail(long productId) {
        return repository.findDetail(productId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Product was not found."));
    }
}
