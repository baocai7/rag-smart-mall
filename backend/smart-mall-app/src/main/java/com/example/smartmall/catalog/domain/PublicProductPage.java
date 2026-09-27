package com.example.smartmall.catalog.domain;

import java.util.List;

public record PublicProductPage(
        List<PublicProductSummary> items,
        long total,
        int page,
        int size) {

    public PublicProductPage {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
