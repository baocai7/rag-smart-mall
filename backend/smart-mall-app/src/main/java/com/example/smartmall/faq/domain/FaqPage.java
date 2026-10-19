package com.example.smartmall.faq.domain;

import java.util.List;

public record FaqPage(List<FaqSummary> items, long total, int page, int size) {
    public FaqPage {
        items = List.copyOf(items);
    }
}
