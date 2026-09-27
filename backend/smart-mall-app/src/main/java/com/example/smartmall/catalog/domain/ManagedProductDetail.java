package com.example.smartmall.catalog.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ManagedProductDetail(
        long id,
        String productNo,
        String title,
        String subtitle,
        Long brandId,
        String brand,
        long categoryId,
        String categoryName,
        List<String> sellingPoints,
        String description,
        String servicePolicy,
        String status,
        int mysqlVersion,
        long esVersion,
        LocalDateTime publishedAt,
        LocalDateTime updatedAt,
        List<ManagedProductMedia> media,
        List<ManagedProductSku> skus,
        List<ManagedProductSpecAxis> specAxes) {

    public ManagedProductDetail {
        sellingPoints = List.copyOf(sellingPoints);
        media = List.copyOf(media);
        skus = List.copyOf(skus);
        specAxes = List.copyOf(specAxes);
    }

    public record ManagedProductMedia(
            long fileId,
            String type,
            boolean main,
            int sort,
            String altText) {
    }

    public record ManagedProductSku(
            long id,
            String code,
            String barcode,
            Map<String, String> specs,
            BigDecimal price,
            BigDecimal marketPrice,
            int weightGrams,
            long stockHint,
            boolean onSale,
            int version) {

        public ManagedProductSku {
            specs = Collections.unmodifiableMap(new LinkedHashMap<>(specs));
        }
    }

    public record ManagedProductSpecAxis(String name, List<String> values) {

        public ManagedProductSpecAxis {
            values = List.copyOf(values);
        }
    }
}
