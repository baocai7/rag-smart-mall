package com.example.smartmall.knowledge.domain;

import java.util.List;

public record KnowledgeSourcePage(
        List<KnowledgeSourceSummary> items,
        long total,
        int page,
        int size) {

    public KnowledgeSourcePage {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
