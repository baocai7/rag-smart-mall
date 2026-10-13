package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.PublicProductCard;
import java.math.BigDecimal;
import java.util.List;

public record PublicProductSearchResult(List<Item> items, long total, boolean totalIsExact,
        int page, int size, boolean hasNext, String mode, boolean degraded, String degradationReason,
        boolean indexStale) {
    public PublicProductSearchResult { items = List.copyOf(items); }
    public record Item(PublicProductCard card, BigDecimal priceHint, boolean stockAvailable) { }
}
