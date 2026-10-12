package com.example.smartmall.search.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Comparator;

/** Immutable, public-search-only product read model. */
public record ProductIndexDocument(
        String productId,
        String productNo,
        String title,
        String subtitle,
        List<String> sellingPoints,
        String description,
        String brandId,
        String brandName,
        String categoryId,
        List<String> categoryPath,
        List<ProductAttribute> attributes,
        List<SkuSummary> skuSummaries,
        BigDecimal priceMin,
        BigDecimal priceMax,
        boolean stockAvailable,
        String status,
        long version,
        LocalDateTime updatedAt,
        List<Double> embedding) {

    public ProductIndexDocument {
        if (productId == null || !productId.matches("[1-9][0-9]*")
                || productNo == null || productNo.isBlank() || title == null || title.isBlank()
                || status == null || !"ON_SALE".equals(status)
                || version < 0 || version == Long.MAX_VALUE || updatedAt == null
                || categoryId == null || !categoryId.matches("[1-9][0-9]*")
                || (brandId != null && !brandId.matches("[1-9][0-9]*"))) {
            throw new IllegalArgumentException("Product index identity or publication state is invalid.");
        }
        if (skuSummaries == null || skuSummaries.isEmpty() || priceMin == null || priceMax == null
                || priceMin.signum() < 0 || priceMax.signum() < 0 || priceMin.compareTo(priceMax) > 0) {
            throw new IllegalArgumentException("Product index price and SKU summary are invalid.");
        }
        if (embedding == null || embedding.isEmpty()
                || embedding.stream().anyMatch(value -> value == null || !Double.isFinite(value)
                        || !Float.isFinite(value.floatValue()))
                || embedding.stream().allMatch(value -> value.floatValue() == 0)) {
            throw new IllegalArgumentException("Product index embedding is invalid.");
        }
        sellingPoints = sellingPoints == null ? List.of() : List.copyOf(sellingPoints);
        categoryPath = categoryPath == null ? List.of() : List.copyOf(categoryPath);
        attributes = attributes == null ? List.of() : List.copyOf(attributes);
        skuSummaries = List.copyOf(skuSummaries);
        if (new HashSet<>(skuSummaries.stream().map(SkuSummary::skuId).toList()).size() != skuSummaries.size()
                || priceMin.compareTo(skuSummaries.stream().map(SkuSummary::price)
                        .min(Comparator.naturalOrder()).orElseThrow()) != 0
                || priceMax.compareTo(skuSummaries.stream().map(SkuSummary::price)
                        .max(Comparator.naturalOrder()).orElseThrow()) != 0
                || categoryPath.isEmpty() || !categoryId.equals(categoryPath.getLast())
                || categoryPath.stream().anyMatch(id -> !id.matches("[1-9][0-9]*"))
                || new HashSet<>(categoryPath).size() != categoryPath.size()) {
            throw new IllegalArgumentException("Product index SKU prices or category hierarchy are inconsistent.");
        }
        embedding = List.copyOf(embedding);
        subtitle = subtitle == null ? "" : subtitle;
        description = description == null ? "" : description;
        brandName = brandName == null ? "" : brandName;
    }

    public record ProductAttribute(String code, String name, String value) {

        public ProductAttribute {
            if (code == null || code.isBlank() || name == null || name.isBlank()
                    || value == null || value.isBlank()) {
                throw new IllegalArgumentException("Product index attribute is invalid.");
            }
        }
    }

    public record SkuSummary(String skuId, String code, BigDecimal price,
            Map<String, String> specs) {

        public SkuSummary {
            if (skuId == null || !skuId.matches("[1-9][0-9]*")
                    || code == null || code.isBlank() || price == null || price.signum() < 0
                    || price.stripTrailingZeros().scale() > 2) {
                throw new IllegalArgumentException("Product index SKU summary is invalid.");
            }
            specs = specs == null ? Map.of() : Map.copyOf(specs);
        }
    }
}
