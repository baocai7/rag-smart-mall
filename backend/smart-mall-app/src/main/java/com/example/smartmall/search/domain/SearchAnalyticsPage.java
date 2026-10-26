package com.example.smartmall.search.domain;

import java.util.List;

public record SearchAnalyticsPage(List<SearchAnalyticsEntry> items, long total, int page, int size) {
    public SearchAnalyticsPage {
        items = List.copyOf(items);
    }
}
