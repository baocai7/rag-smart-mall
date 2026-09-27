package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.domain.PublicProductPage;
import com.example.smartmall.catalog.domain.PublicProductSummary;
import java.util.List;

public record PublicProductPageResponse(
        List<Item> items,
        long total,
        int page,
        int size) {

    public static PublicProductPageResponse from(PublicProductPage page) {
        return new PublicProductPageResponse(
                page.items().stream().map(Item::from).toList(),
                page.total(),
                page.page(),
                page.size());
    }

    public record Item(
            String id,
            String title,
            String brand,
            String price,
            String cover,
            boolean onSale,
            String categoryId,
            String categoryName,
            String subtitle,
            String defaultSkuId) {

        private static Item from(PublicProductSummary summary) {
            return new Item(
                    Long.toUnsignedString(summary.id()),
                    summary.title(),
                    summary.brand(),
                    summary.price().toPlainString(),
                    summary.coverFileId() == null ? ""
                            : "/api/v1/files/" + Long.toUnsignedString(summary.coverFileId())
                                    + "/content",
                    true,
                    Long.toUnsignedString(summary.categoryId()),
                    summary.categoryName(),
                    summary.subtitle(),
                    summary.defaultSkuId() == null ? null
                            : Long.toUnsignedString(summary.defaultSkuId()));
        }
    }
}
