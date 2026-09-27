package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.domain.ManagedProductDetail;
import java.util.List;
import java.util.Map;

public record AdminProductDetailResponse(
        String id,
        String productNo,
        String title,
        String subtitle,
        String brandId,
        String brand,
        String categoryId,
        String categoryName,
        String cover,
        List<String> images,
        List<String> sellingPoints,
        String description,
        String usageSummary,
        String servicePolicy,
        String status,
        int mysqlVersion,
        long esVersion,
        String publishedAt,
        String updatedAt,
        List<Media> media,
        List<Sku> skus,
        List<SpecAxis> specAxes) {

    public static AdminProductDetailResponse from(ManagedProductDetail detail) {
        List<Media> media = detail.media().stream().map(Media::from).toList();
        List<String> images = media.stream()
                .filter(item -> "IMAGE".equals(item.type()))
                .map(Media::url)
                .toList();
        return new AdminProductDetailResponse(
                Long.toUnsignedString(detail.id()),
                detail.productNo(),
                detail.title(),
                detail.subtitle(),
                detail.brandId() == null ? "" : Long.toUnsignedString(detail.brandId()),
                detail.brand(),
                Long.toUnsignedString(detail.categoryId()),
                detail.categoryName(),
                images.isEmpty() ? "" : images.getFirst(),
                images,
                detail.sellingPoints(),
                detail.description(),
                "",
                detail.servicePolicy(),
                detail.status(),
                detail.mysqlVersion(),
                detail.esVersion(),
                detail.publishedAt() == null ? "" : detail.publishedAt().toString(),
                detail.updatedAt().toString(),
                media,
                detail.skus().stream().map(Sku::from).toList(),
                detail.specAxes().stream()
                        .map(axis -> new SpecAxis(axis.name(), axis.values()))
                        .toList());
    }

    public record Media(
            String fileId,
            String url,
            String type,
            boolean main,
            int sort,
            String altText) {

        private static Media from(ManagedProductDetail.ManagedProductMedia media) {
            String fileId = Long.toUnsignedString(media.fileId());
            return new Media(
                    fileId,
                    "/api/v1/admin/files/" + fileId + "/content",
                    media.type(),
                    media.main(),
                    media.sort(),
                    media.altText());
        }
    }

    public record Sku(
            String id,
            String code,
            String barcode,
            Map<String, String> specs,
            String price,
            String marketPrice,
            int weightGrams,
            long stockHint,
            boolean onSale,
            int version) {

        private static Sku from(ManagedProductDetail.ManagedProductSku sku) {
            return new Sku(
                    Long.toUnsignedString(sku.id()),
                    sku.code(),
                    sku.barcode(),
                    sku.specs(),
                    sku.price().toPlainString(),
                    sku.marketPrice() == null ? "" : sku.marketPrice().toPlainString(),
                    sku.weightGrams(),
                    sku.stockHint(),
                    sku.onSale(),
                    sku.version());
        }
    }

    public record SpecAxis(String name, List<String> values) {
    }
}
