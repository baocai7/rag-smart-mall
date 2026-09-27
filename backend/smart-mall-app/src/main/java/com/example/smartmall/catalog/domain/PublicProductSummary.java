package com.example.smartmall.catalog.domain;

import java.math.BigDecimal;

public record PublicProductSummary(
        long id,
        String title,
        String brand,
        BigDecimal price,
        Long coverFileId,
        long categoryId,
        String categoryName,
        String subtitle,
        Long defaultSkuId) {
}
