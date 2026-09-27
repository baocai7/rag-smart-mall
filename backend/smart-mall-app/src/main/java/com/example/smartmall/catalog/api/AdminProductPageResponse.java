package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.domain.ManagedProductPage;
import com.example.smartmall.catalog.domain.ManagedProductSummary;
import java.util.List;

public record AdminProductPageResponse(
        List<Item> items,
        long total,
        int page,
        int size) {

    public static AdminProductPageResponse from(ManagedProductPage page) {
        return new AdminProductPageResponse(
                page.items().stream().map(Item::from).toList(),
                page.total(),
                page.page(),
                page.size());
    }

    public record Item(
            String id,
            String productNo,
            String title,
            String brand,
            String cover,
            String categoryId,
            String categoryName,
            long skuCount,
            String status,
            int mysqlVersion,
            long esVersion,
            String updatedAt,
            String price) {

        private static Item from(ManagedProductSummary summary) {
            return new Item(
                    Long.toUnsignedString(summary.id()),
                    summary.productNo(),
                    summary.title(),
                    summary.brand(),
                    summary.coverFileId() == null ? ""
                            : "/api/v1/admin/files/" + Long.toUnsignedString(summary.coverFileId())
                                    + "/content",
                    Long.toUnsignedString(summary.categoryId()),
                    summary.categoryName(),
                    summary.skuCount(),
                    summary.status(),
                    summary.mysqlVersion(),
                    summary.esVersion(),
                    summary.updatedAt().toString(),
                    summary.price().toPlainString());
        }
    }
}
