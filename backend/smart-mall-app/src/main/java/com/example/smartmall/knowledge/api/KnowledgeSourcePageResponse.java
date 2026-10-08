package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.domain.KnowledgeSourcePage;
import java.util.List;

public record KnowledgeSourcePageResponse(
        List<KnowledgeSourceResponse> items,
        long total,
        int page,
        int size) {

    public static KnowledgeSourcePageResponse from(KnowledgeSourcePage page) {
        return new KnowledgeSourcePageResponse(
                page.items().stream().map(KnowledgeSourceResponse::from).toList(),
                page.total(),
                page.page(),
                page.size());
    }
}
