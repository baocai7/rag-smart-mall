package com.example.smartmall.catalog.domain;

import java.util.Optional;

public interface PublicProductRepository {

    PublicProductPage findPage(PublicProductQuery query);

    Optional<PublicProductDetail> findDetail(long productId);
}
