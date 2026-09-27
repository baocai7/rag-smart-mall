package com.example.smartmall.catalog.domain;

import java.util.List;

public record ManagedProductPage(
        List<ManagedProductSummary> items,
        long total,
        int page,
        int size) {

    public ManagedProductPage {
        items = List.copyOf(items);
    }
}
