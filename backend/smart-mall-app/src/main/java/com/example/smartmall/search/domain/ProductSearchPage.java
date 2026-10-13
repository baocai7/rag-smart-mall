package com.example.smartmall.search.domain;

import java.util.List;

/** BM25 totals are exact; kNN totals describe only its bounded candidate window. */
public record ProductSearchPage(List<ProductSearchHit> items, long total, boolean totalIsExact,
        int page, int pageSize) {
    public ProductSearchPage {
        if (items == null || total < 0 || page < 1 || pageSize < 1 || items.size() > pageSize) {
            throw new IllegalArgumentException("Product search page is invalid.");
        }
        items = List.copyOf(items);
    }

    public boolean hasNext() {
        return (long) page * pageSize < total;
    }
}
