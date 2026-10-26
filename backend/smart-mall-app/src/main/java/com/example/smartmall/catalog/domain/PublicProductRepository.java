package com.example.smartmall.catalog.domain;

import java.util.Optional;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;

public interface PublicProductRepository {

    PublicProductPage findPage(PublicProductQuery query);

    Optional<PublicProductDetail> findDetail(long productId);

    List<PublicProductSummary> findSummariesByIds(List<Long> productIds);

    List<PublicProductSummary> findGuideEligibleByIds(List<Long> productIds, String categoryId,
            BigDecimal budgetMin, BigDecimal budgetMax, Map<String, String> specs,
            List<String> excludeBrands, boolean onlyInStock);
}
