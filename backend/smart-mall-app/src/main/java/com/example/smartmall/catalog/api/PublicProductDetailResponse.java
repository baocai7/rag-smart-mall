package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.domain.PublicProductDetail;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record PublicProductDetailResponse(
        String id,
        String title,
        String brand,
        String price,
        String cover,
        boolean onSale,
        String categoryId,
        String categoryName,
        String subtitle,
        List<String> images,
        List<String> sellingPoints,
        String description,
        String usageSummary,
        String servicePolicy,
        List<SpecRow> specsTable,
        List<Sku> skus,
        List<SpecAxis> specAxes) {

    public static PublicProductDetailResponse from(PublicProductDetail detail) {
        List<String> images = detail.imageFileIds().stream()
                .map(fileId -> "/api/v1/files/" + Long.toUnsignedString(fileId) + "/content")
                .toList();
        List<Sku> skus = detail.skus().stream().map(Sku::from).toList();
        BigDecimal displayPrice = detail.skus().stream()
                .map(PublicProductDetail.PublicProductSku::price)
                .min(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO.setScale(2));
        return new PublicProductDetailResponse(
                Long.toUnsignedString(detail.id()),
                detail.title(),
                detail.brand(),
                displayPrice.toPlainString(),
                images.isEmpty() ? "" : images.getFirst(),
                true,
                Long.toUnsignedString(detail.categoryId()),
                detail.categoryName(),
                detail.subtitle(),
                images,
                detail.sellingPoints(),
                detail.description(),
                "",
                detail.servicePolicy(),
                detail.attributes().stream()
                        .map(attribute -> new SpecRow(attribute.label(), attribute.value()))
                        .toList(),
                skus,
                detail.specAxes().stream()
                        .map(axis -> new SpecAxis(axis.name(), axis.values()))
                        .toList());
    }

    public record SpecRow(String label, String value) {
    }

    public record Sku(
            String id,
            String code,
            Map<String, String> specs,
            String price,
            long stockHint,
            boolean onSale) {

        private static Sku from(PublicProductDetail.PublicProductSku sku) {
            return new Sku(
                    Long.toUnsignedString(sku.id()),
                    sku.code(),
                    sku.specs(),
                    sku.price().toPlainString(),
                    sku.stockHint(),
                    true);
        }
    }

    public record SpecAxis(String name, List<String> values) {
    }
}
