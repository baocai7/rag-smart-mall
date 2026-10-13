package com.example.smartmall.catalog.domain;

import java.util.Optional;
import java.util.List;

public interface PublicProductRepository {

    PublicProductPage findPage(PublicProductQuery query);

    Optional<PublicProductDetail> findDetail(long productId);

    List<PublicProductSummary> findSummariesByIds(List<Long> productIds);
}
