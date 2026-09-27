package com.example.smartmall.catalog.domain;

import java.util.Optional;

public interface PublicProductRepository {

    Optional<PublicProductDetail> findDetail(long productId);
}
