package com.example.smartmall.catalog.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.HashSet;

/** Stable catalog application contract consumed by search indexing; no persistence types leak out. */
public record CatalogProductIndexView(
        long id,
        String productNo,
        String title,
        String subtitle,
        Long brandId,
        String brandName,
        long categoryId,
        List<String> categoryPath,
        List<String> sellingPoints,
        String description,
        List<Attribute> attributes,
        List<Sku> skus,
        String status,
        long version,
        LocalDateTime updatedAt) {

    public CatalogProductIndexView {
        if (id <= 0 || productNo == null || productNo.isBlank() || title == null || title.isBlank()
                || status == null || version < 0 || version == Long.MAX_VALUE || updatedAt == null
                || categoryId <= 0 || (brandId != null && brandId <= 0)) {
            throw new IllegalArgumentException("Catalog product index view identity is invalid.");
        }
        categoryPath = categoryPath == null ? List.of() : List.copyOf(categoryPath);
        sellingPoints = sellingPoints == null ? List.of() : List.copyOf(sellingPoints);
        attributes = attributes == null ? List.of() : List.copyOf(attributes);
        skus = skus == null ? List.of() : List.copyOf(skus);
        if (categoryPath.isEmpty() || !Long.toString(categoryId).equals(categoryPath.getLast())
                || categoryPath.stream().anyMatch(value -> !value.matches("[1-9][0-9]*"))
                || new HashSet<>(categoryPath).size() != categoryPath.size()
                || new HashSet<>(skus.stream().map(Sku::id).toList()).size() != skus.size()) {
            throw new IllegalArgumentException("Catalog index hierarchy or SKU identity is invalid.");
        }
        subtitle = subtitle == null ? "" : subtitle;
        description = description == null ? "" : description;
        brandName = brandName == null ? "" : brandName;
    }

    public record Attribute(String code, String name, String value) {
        public Attribute {
            if (code == null || code.isBlank() || name == null || name.isBlank()
                    || value == null || value.isBlank()) {
                throw new IllegalArgumentException("Catalog index attribute is invalid.");
            }
        }
    }

    public record Sku(long id, String code, BigDecimal price, Map<String, String> specs,
            long stockHint) {

        public Sku {
            if (id <= 0 || code == null || code.isBlank() || price == null || price.signum() < 0
                    || price.stripTrailingZeros().scale() > 2 || stockHint < 0) {
                throw new IllegalArgumentException("Catalog product index SKU is invalid.");
            }
            specs = specs == null ? Map.of() : Map.copyOf(specs);
        }
    }
}
