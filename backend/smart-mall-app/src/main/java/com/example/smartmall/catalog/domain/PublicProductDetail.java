package com.example.smartmall.catalog.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record PublicProductDetail(
        long id,
        String title,
        String subtitle,
        String brand,
        long categoryId,
        String categoryName,
        List<String> sellingPoints,
        String description,
        String servicePolicy,
        List<Long> imageFileIds,
        List<PublicProductAttribute> attributes,
        List<PublicProductSku> skus,
        List<PublicProductSpecAxis> specAxes) {

    public record PublicProductAttribute(String label, String value) {
    }

    public record PublicProductSku(
            long id,
            String code,
            Map<String, String> specs,
            BigDecimal price,
            long stockHint) {
    }

    public record PublicProductSpecAxis(String name, List<String> values) {
    }
}
