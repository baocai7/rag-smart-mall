package com.example.smartmall.search.domain;

import java.util.List;

/** Bounded results from one knowledge retriever. */
public record KnowledgeSearchPage(List<KnowledgeSearchHit> items, long total,
        boolean totalIsExact, KnowledgeSearchRetriever retriever) {
    public KnowledgeSearchPage {
        if (items == null || items.size() > 10 || total < items.size() || retriever == null
                || items.stream().anyMatch(item -> item == null || item.retriever() != retriever)
                || items.stream().map(KnowledgeSearchHit::chunkId).distinct().count() != items.size()) {
            throw new IllegalArgumentException("Knowledge search page is invalid.");
        }
        items = List.copyOf(items);
    }
}
